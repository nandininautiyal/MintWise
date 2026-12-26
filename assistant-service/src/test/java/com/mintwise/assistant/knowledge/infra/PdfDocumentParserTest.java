package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.EntryType;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Layout;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Draws a small PDF with the same layout as the Act (made-up text) and parses it. */
class PdfDocumentParserTest {

	private static final PDFont NORMAL = new PDType1Font(FontName.HELVETICA);

	private static final PDFont BOLD = new PDType1Font(FontName.HELVETICA_BOLD);

	private PDDocument pdf;

	@BeforeEach
	void drawPdf() throws IOException {
		pdf = new PDDocument();
		try (PDPageContentStream page = newPage()) {
			draw(page, BOLD, 9, 24, 700, "Made-up tax.");
			draw(page, BOLD, 9, 24, 685, "7.");
			draw(page, NORMAL, 9, 42, 685, "(1) Tax shall be computed under this section or sub-section");
			draw(page, NORMAL, 9, 24, 670, "(4) or (5) at the rate in the Table:-");
			draw(page, NORMAL, 9, 180, 655, "TABLE");
			drawTableHeader(page, 640);
			drawRow(page, 610, "1.", "Upto 100", "Nil");
			drawRow(page, 595, "2.", "From 101 to 200, where the", "5%");
			// A footnote with old wording, in a smaller font.
			draw(page, NORMAL, 8, 24, 100, "3. Prior to its substitution, the rate was 99%");
		}
		try (PDPageContentStream page = newPage()) {
			drawTableHeader(page, 700);
			draw(page, NORMAL, 9, 76, 670, "person is resident");
			drawRow(page, 655, "3.", "Above 200", "30%");
			draw(page, NORMAL, 9, 24, 640, "(2) No deduction shall be allowed for the following, namely:");
			draw(page, NORMAL, 9, 54, 625, "(a) food; and");
			draw(page, NORMAL, 9, 54, 610, "(b) rent.");
			draw(page, BOLD, 9, 24, 595, "Next section.");
			draw(page, BOLD, 9, 24, 580, "8.");
			draw(page, NORMAL, 9, 42, 580, "(1) This is not part of section 7.");
		}
	}

	@AfterEach
	void close() throws IOException {
		pdf.close();
	}

	@Test
	void readsOneSectionWithItsTableAcrossPages() throws IOException {
		ParsedDocument document = parser().parse(section("7", "Made-up tax"));

		assertThat(document.units()).extracting(LegalUnit::label).containsExactly("(1)", "(2)");
		assertThat(document.units().get(0).paragraphs()).containsExactly(
				Paragraph.text("(1) Tax shall be computed under this section or sub-section (4) or (5) at the rate in the Table:-"),
				rateRow("Sl. No.: 1 | Total income: Upto 100 | Rate of tax: Nil"),
				rateRow("Sl. No.: 2 | Total income: From 101 to 200, where the person is resident | Rate of tax: 5%"),
				rateRow("Sl. No.: 3 | Total income: Above 200 | Rate of tax: 30%"));
		assertThat(document.units().get(1).paragraphs()).extracting(Paragraph::text)
			.containsExactly("(2) No deduction shall be allowed for the following, namely:", "(a) food; and", "(b) rent.");
	}

	@Test
	void failsIfTheSectionNumberHasAnotherTitle() {
		assertThatThrownBy(() -> parser().parse(section("7", "Something else")))
			.isInstanceOf(CorpusException.class)
			.hasMessageContaining("Made-up tax");
	}

	@Test
	void failsIfTheSectionIsNotOnThePage() {
		assertThatThrownBy(() -> parser().parse(section("99", "Made-up tax")))
			.isInstanceOf(CorpusException.class)
			.hasMessageContaining("section 99 is not on page 1");
	}

	private PdfDocumentParser parser() {
		return new PdfDocumentParser(pdf, new Layout(null, null, null, null, 8.5f, null, null));
	}

	private static Entry section(String number, String title) {
		return new Entry("S" + number, "file", 1, EntryType.SECTION, "Section " + number, title, "Act", Law.ITA_2025,
				"2026-27", "test", number, null, null, null, null, null, null);
	}

	private static Paragraph rateRow(String text) {
		return new Paragraph(Paragraph.Kind.RATE_ROW, text);
	}

	private PDPageContentStream newPage() throws IOException {
		PDPage page = new PDPage();
		pdf.addPage(page);
		return new PDPageContentStream(pdf, page);
	}

	private static void drawTableHeader(PDPageContentStream page, float y) throws IOException {
		drawRow(page, y, "Sl. No.", "Total income", "Rate of tax");
		draw(page, NORMAL, 9, 45, y - 15, "A");
		draw(page, NORMAL, 9, 120, y - 15, "B");
		draw(page, NORMAL, 9, 350, y - 15, "C");
	}

	private static void drawRow(PDPageContentStream page, float y, String a, String b, String c) throws IOException {
		draw(page, NORMAL, 9, 34, y, a);
		draw(page, NORMAL, 9, 76, y, b);
		draw(page, NORMAL, 9, 335, y, c);
	}

	private static void draw(PDPageContentStream page, PDFont font, float size, float x, float y, String text)
			throws IOException {
		page.beginText();
		page.setFont(font, size);
		page.newLineAtOffset(x, y);
		page.showText(text);
		page.endText();
	}

}
