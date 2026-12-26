package com.mintwise.assistant.knowledge.infra;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mintwise.assistant.knowledge.infra.CorpusProperties.Layout;
import com.mintwise.assistant.knowledge.infra.TextLine.Word;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Reads the lines of one PDF page. A PDF stores characters with coordinates, not lines or tables, so
 * characters are grouped by height into lines, and by gaps into words. Characters outside the
 * {@link Layout} (footnotes, page headers, margin notes) are dropped here.
 */
class PdfLineReader {

	/** Characters whose baselines are at most this far apart (in points) are on the same line. */
	private static final float SAME_LINE = 3f;

	/** A gap wider than this share of the font size separates two words. */
	private static final float WORD_GAP = 0.2f;

	/**
	 * With a space character in it, a narrower gap is enough. A space without any gap is ignored: some
	 * table cells are padded with spaces that lie on top of the next column's text.
	 */
	private static final float WORD_GAP_WITH_SPACE = 0.08f;

	private final PDDocument document;

	private final Layout layout;

	private final CharacterCollector collector = new CharacterCollector();

	PdfLineReader(PDDocument document, Layout layout) {
		this.document = document;
		this.layout = layout;
	}

	int pageCount() {
		return document.getNumberOfPages();
	}

	List<TextLine> readPage(int page) throws IOException {
		List<TextPosition> characters = collector.collect(page);
		characters.removeIf(character -> !isBodyText(character));
		characters.sort(Comparator.comparing(TextPosition::getYDirAdj));

		List<TextLine> lines = new ArrayList<>();
		List<TextPosition> line = new ArrayList<>();
		for (TextPosition character : characters) {
			if (!line.isEmpty() && character.getYDirAdj() - line.getFirst().getYDirAdj() > SAME_LINE) {
				addLine(lines, page, line);
				line.clear();
			}
			line.add(character);
		}
		addLine(lines, page, line);
		return lines;
	}

	private boolean isBodyText(TextPosition c) {
		float size = c.getFontSizeInPt();
		String font = c.getFont().getName();
		return c.getYDirAdj() >= layout.top() && c.getYDirAdj() <= layout.bottom()
				&& c.getXDirAdj() >= layout.left() && c.getXDirAdj() <= layout.right() && size >= layout.minFontSize()
				&& size <= layout.maxFontSize()
				&& (font == null || layout.skipFonts().stream().noneMatch(font::contains));
	}

	private static void addLine(List<TextLine> lines, int page, List<TextPosition> characters) {
		if (characters.stream().allMatch(character -> character.getUnicode().isBlank())) {
			return;
		}
		characters.sort(Comparator.comparing(TextPosition::getXDirAdj));
		List<Word> words = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		TextPosition first = null;
		TextPosition previous = null;
		boolean spaceBefore = false;
		for (TextPosition character : characters) {
			if (character.getUnicode().isBlank()) {
				spaceBefore = true;
				continue;
			}
			if (previous == null) {
				first = character;
			}
			else {
				float gap = (character.getXDirAdj() - endX(previous)) / character.getFontSizeInPt();
				if (gap > (spaceBefore ? WORD_GAP_WITH_SPACE : WORD_GAP)) {
					words.add(word(text, first, previous));
					text.setLength(0);
					first = character;
				}
			}
			text.append(character.getUnicode());
			previous = character;
			spaceBefore = false;
		}
		words.add(word(text, first, previous));
		lines.add(new TextLine(page, words));
	}

	private static Word word(StringBuilder text, TextPosition first, TextPosition last) {
		String font = first.getFont().getName();
		return new Word(text.toString(), first.getXDirAdj(), endX(last), font != null && font.contains("Bold"));
	}

	private static float endX(TextPosition character) {
		return character.getXDirAdj() + character.getWidthDirAdj();
	}

	/** PDFBox's text stripper, used only to receive every character with its position. */
	private final class CharacterCollector extends PDFTextStripper {

		private final List<TextPosition> collected = new ArrayList<>();

		private int page;

		CharacterCollector() {
			// We hand over one page ourselves, so PDFBox's own page counter stays at 0.
			setStartPage(0);
		}

		List<TextPosition> collect(int pageNumber) throws IOException {
			page = pageNumber;
			collected.clear();
			// "document" alone would be a field of PDFTextStripper with the same name.
			getText(PdfLineReader.this.document);
			return new ArrayList<>(collected);
		}

		/** The original walks through all pages of the document to find ours, which is slow for 686 pages. */
		@Override
		protected void processPages(PDPageTree pages) throws IOException {
			processPage(pages.get(page - 1));
		}

		@Override
		protected void processTextPosition(TextPosition character) {
			collected.add(character);
		}

	}

}
