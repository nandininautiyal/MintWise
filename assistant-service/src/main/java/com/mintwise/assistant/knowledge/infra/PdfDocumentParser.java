package com.mintwise.assistant.knowledge.infra;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.EntryType;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Layout;
import com.mintwise.assistant.knowledge.infra.TextLine.Word;
import org.apache.pdfbox.pdmodel.PDDocument;

/** Finds the lines of one entry in a PDF and hands them to {@link LegalTextAssembler}. */
class PdfDocumentParser {

	private final PdfLineReader reader;

	PdfDocumentParser(PDDocument document, Layout layout) {
		this.reader = new PdfLineReader(document, layout);
	}

	ParsedDocument parse(Entry entry) throws IOException {
		List<TextLine> lines = entry.section() != null ? sectionLines(entry) : linesBetweenMarkers(entry);
		List<LegalUnit> units = new LegalTextAssembler(entry).assemble(lines);
		if (units.isEmpty()) {
			throw new CorpusException(entry.id() + ": found the start on page " + entry.page() + " but no text after it");
		}
		return new ParsedDocument(entry.id(), entry.ref(), entry.headingPath(), units);
	}

	/**
	 * A section of the Act starts with its number in bold, under its title in bold. It ends at the
	 * next bold section number.
	 */
	private List<TextLine> sectionLines(Entry entry) throws IOException {
		List<TextLine> result = new ArrayList<>();
		StringBuilder boldLinesBefore = new StringBuilder();
		boolean started = false;
		for (int page = entry.page(); page <= reader.pageCount(); page++) {
			for (TextLine line : reader.readPage(page)) {
				String number = sectionNumber(line);
				if (started && (number != null || line.allBold() && line.text().startsWith("SCHEDULE"))) {
					return withoutTrailingHeadings(result);
				}
				if (entry.section().equals(number)) {
					checkTitle(entry, boldLinesBefore.toString());
					started = true;
					// Drop the number itself: "202. (1) ..." becomes "(1) ...".
					result.add(new TextLine(page, line.words().subList(1, line.words().size())));
				}
				else if (started) {
					result.add(line);
				}
				else if (line.allBold()) {
					TextCleaner.join(boldLinesBefore, line.text());
				}
			}
			if (!started) {
				throw new CorpusException(entry.id() + ": section " + entry.section() + " is not on page " + page);
			}
		}
		return withoutTrailingHeadings(result);
	}

	private static String sectionNumber(TextLine line) {
		Word first = line.words().getFirst();
		return line.words().size() > 1 && first.bold() && first.text().matches("\\d+[A-Z]?\\.")
				? first.text().substring(0, first.text().length() - 1) : null;
	}

	/** Guards against a wrong section number in sources.yaml: the title must be the one in the PDF. */
	private static void checkTitle(Entry entry, String boldLinesBefore) {
		if (!lettersOf(boldLinesBefore).endsWith(lettersOf(entry.title()))) {
			throw new CorpusException(entry.id() + ": the PDF's title of section " + entry.section() + " is \""
					+ boldLinesBefore + "\", sources.yaml says \"" + entry.title() + "\"");
		}
	}

	private static String lettersOf(String text) {
		return text.replaceAll("[^\\p{L}]", "").toLowerCase();
	}

	/** The last lines are the title of the next section, and perhaps of the next chapter. */
	private static List<TextLine> withoutTrailingHeadings(List<TextLine> lines) {
		while (!lines.isEmpty() && (lines.getLast().allBold() || lines.getLast().text().matches("[A-Z][0-9]?\\.—.*"))) {
			lines.removeLast();
		}
		return lines;
	}

	private List<TextLine> linesBetweenMarkers(Entry entry) throws IOException {
		List<TextLine> result = new ArrayList<>();
		boolean started = false;
		for (int page = entry.page(); page <= reader.pageCount(); page++) {
			for (TextLine line : reader.readPage(page)) {
				String text = TextCleaner.clean(line.text());
				if (started && entry.end() != null && text.startsWith(entry.end())) {
					return result;
				}
				if (!started && text.startsWith(entry.start())) {
					started = true;
					if (entry.type() == EntryType.SECTION) {
						line = new TextLine(page, line.words().subList(1, line.words().size()));
					}
				}
				if (started) {
					result.add(line);
				}
			}
			if (!started) {
				throw new CorpusException(entry.id() + ": \"" + entry.start() + "\" is not on page " + page);
			}
		}
		if (entry.end() != null) {
			throw new CorpusException(entry.id() + ": the end marker \"" + entry.end() + "\" was not found");
		}
		return result;
	}

}
