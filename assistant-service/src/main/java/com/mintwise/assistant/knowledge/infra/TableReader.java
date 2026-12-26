package com.mintwise.assistant.knowledge.infra;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.infra.TextLine.Word;

/**
 * Rebuilds one table from printed lines and writes every row on one line, with its column names:
 * "Sl. No.: 2 | Total income: From ₹ 400001 to ₹ 800000 | Rate of tax: 5%". So a row still makes sense
 * when it is read alone.
 * <p>
 * The columns come from the empty vertical strips between them. Between the middles of two
 * neighbouring columns there must be a strip that no line of the table crosses. The first line that
 * closes such a strip is ordinary text again, so the table has ended.
 */
class TableReader {

	/** Narrower than this (in points) is a space between words, not a strip between columns. */
	private static final float MIN_STRIP = 5f;

	private static final Pattern RATE_COLUMN = Pattern
		.compile("(?i)rates? of (income-)?tax|rate of surcharge|maximum amount not chargeable");

	private final List<Float> columnMiddles;

	private final List<String> columnNames = new ArrayList<>();

	private final Pattern rowStart;

	private final float leftEdge;

	private final List<TextLine> lines = new ArrayList<>();

	private final List<List<StringBuilder>> rows = new ArrayList<>();

	/**
	 * @param rowStart what the first column of a new row starts with
	 * @param leftEdge lines that start further left than this are not part of the table
	 */
	TableReader(List<Float> columnMiddles, List<TextLine> headerLines, Pattern rowStart, float leftEdge) {
		this.columnMiddles = columnMiddles;
		this.rowStart = rowStart;
		this.leftEdge = leftEdge;
		setColumnNames(headerLines);
	}

	/** For a table without a header line that can be split into columns. */
	TableReader(List<Float> columnMiddles, Pattern rowStart, float leftEdge, List<String> columnNames) {
		this(columnMiddles, List.of(), rowStart, leftEdge);
		this.columnNames.clear();
		this.columnNames.addAll(columnNames);
	}

	private void setColumnNames(List<TextLine> headerLines) {
		List<Float> borders = borders(headerLines);
		List<StringBuilder> names = emptyCells();
		for (TextLine line : headerLines) {
			addToCells(line, borders != null ? borders : middlesOfGaps(), names);
		}
		for (int column = 0; column < names.size(); column++) {
			String name = names.get(column).toString();
			long sameName = names.stream().filter(other -> other.toString().equals(name)).count();
			// Two columns called "Amount" are told apart by their letter, which the law's text refers to.
			columnNames.add(sameName > 1 ? name + " (column " + (char) ('A' + column) + ")" : name);
		}
	}

	/** @return false if the line doesn't belong to the table; the table has ended then */
	boolean add(TextLine line) {
		if (line.x() < leftEdge) {
			return false;
		}
		lines.add(line);
		if (borders(lines) == null) {
			lines.removeLast();
			return false;
		}
		return true;
	}

	/**
	 * Closes the current page's part. The next page can have slightly different column positions, so
	 * each page's lines are sorted into columns on their own.
	 */
	void endPage() {
		List<Float> borders = borders(lines);
		for (TextLine line : lines) {
			boolean newRow = rowStart.matcher(textLeftOf(line, borders.getFirst())).find();
			if (newRow || rows.isEmpty()) {
				rows.add(emptyCells());
			}
			addToCells(line, borders, rows.getLast());
		}
		lines.clear();
	}

	int columns() {
		return columnMiddles.size();
	}

	/** @param keep row numbers to keep; empty means all */
	List<Paragraph> paragraphs(List<String> keep) {
		Paragraph.Kind kind = RATE_COLUMN.matcher(String.join(" ", columnNames)).find() ? Paragraph.Kind.RATE_ROW
				: Paragraph.Kind.TABLE_ROW;
		List<Paragraph> paragraphs = new ArrayList<>();
		for (List<StringBuilder> row : rows) {
			if (keep.isEmpty() || keep.contains(rowNumber(row))) {
				paragraphs.add(new Paragraph(kind, describe(row)));
			}
		}
		return paragraphs;
	}

	/** "2." becomes "2". */
	private static String rowNumber(List<StringBuilder> row) {
		return row.getFirst().toString().strip().replaceAll("(?<=\\d)\\.$", "");
	}

	private String describe(List<StringBuilder> row) {
		List<String> cells = new ArrayList<>();
		for (int column = 0; column < row.size(); column++) {
			String cell = (column == 0) ? rowNumber(row) : row.get(column).toString().strip();
			if (!cell.isEmpty()) {
				cells.add(columnNames.get(column) + ": " + cell);
			}
		}
		return String.join(" | ", cells);
	}

	private List<StringBuilder> emptyCells() {
		List<StringBuilder> cells = new ArrayList<>();
		columnMiddles.forEach(middle -> cells.add(new StringBuilder()));
		return cells;
	}

	private static void addToCells(TextLine line, List<Float> borders, List<StringBuilder> cells) {
		List<StringBuilder> parts = new ArrayList<>();
		cells.forEach(cell -> parts.add(new StringBuilder()));
		for (Word word : line.words()) {
			int column = 0;
			while (column < borders.size() && word.x() > borders.get(column)) {
				column++;
			}
			parts.get(column).append(parts.get(column).isEmpty() ? "" : " ").append(word.text());
		}
		for (int column = 0; column < cells.size(); column++) {
			TextCleaner.join(cells.get(column), parts.get(column).toString());
		}
	}

	private static String textLeftOf(TextLine line, float border) {
		StringBuilder text = new StringBuilder();
		line.words().stream().filter(word -> word.x() <= border).forEach(word -> text.append(word.text()).append(' '));
		return text.toString();
	}

	private List<Float> middlesOfGaps() {
		List<Float> middles = new ArrayList<>();
		for (int i = 0; i + 1 < columnMiddles.size(); i++) {
			middles.add((columnMiddles.get(i) + columnMiddles.get(i + 1)) / 2);
		}
		return middles;
	}

	/** The middle of the widest empty strip between each pair of columns; null if a pair has none. */
	private List<Float> borders(List<TextLine> tableLines) {
		List<Float> borders = new ArrayList<>();
		for (int i = 0; i + 1 < columnMiddles.size(); i++) {
			Float border = widestStrip(tableLines, columnMiddles.get(i), columnMiddles.get(i + 1));
			if (border == null) {
				return null;
			}
			borders.add(border);
		}
		return borders;
	}

	private static Float widestStrip(List<TextLine> tableLines, float from, float to) {
		List<Word> inBetween = tableLines.stream()
			.flatMap(line -> line.words().stream())
			.filter(word -> word.endX() > from && word.x() < to)
			.sorted((a, b) -> Float.compare(a.x(), b.x()))
			.toList();
		float widest = 0;
		float middle = 0;
		float coveredUntil = from;
		for (Word word : inBetween) {
			if (word.x() - coveredUntil > widest) {
				widest = word.x() - coveredUntil;
				middle = coveredUntil + widest / 2;
			}
			coveredUntil = Math.max(coveredUntil, word.endX());
		}
		if (to - coveredUntil > widest) {
			widest = to - coveredUntil;
			middle = coveredUntil + widest / 2;
		}
		return widest >= MIN_STRIP ? middle : null;
	}

}
