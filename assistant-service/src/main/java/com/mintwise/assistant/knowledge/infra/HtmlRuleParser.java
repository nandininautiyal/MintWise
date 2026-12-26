package com.mintwise.assistant.knowledge.infra;

import java.util.ArrayList;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/**
 * Reads the saved web page of an income-tax rule with jsoup. Only the article that holds the rule is
 * read, so menus, scripts and footers never get in.
 */
class HtmlRuleParser {

	private static final String RULE_TEXT = "article .doc-view-content-main";

	ParsedDocument parse(String html, Entry entry) {
		Element rule = Jsoup.parse(html).selectFirst(RULE_TEXT);
		if (rule == null) {
			throw new CorpusException(entry.id() + ": the page has no element " + RULE_TEXT);
		}
		List<LegalUnit> units = new ArrayList<>();
		String label = "";
		List<Paragraph> paragraphs = new ArrayList<>();
		// The page has two kinds of tables: "list" ones only indent clauses, "allborder" ones are real.
		for (Element element : rule.select("p, table.list tr, table.allborder")) {
			String text = element.text().strip();
			if (element.is("table")) {
				paragraphs.addAll(tableRows(element));
				continue;
			}
			if (element.is("p") && element.selectFirst("b") != null) {
				// The title, the word TABLE, or the rule number in front of "(1)".
				text = element.ownText().strip();
			}
			if (text.isEmpty()) {
				continue;
			}
			if (element.is("p") && text.matches("(?s)\\(\\d+\\).*")) {
				addUnit(units, entry, label, paragraphs);
				paragraphs = new ArrayList<>();
				label = text.substring(0, text.indexOf(')') + 1);
			}
			paragraphs.add(Paragraph.text(text));
		}
		addUnit(units, entry, label, paragraphs);
		return new ParsedDocument(entry.id(), entry.ref(), entry.headingPath(), units);
	}

	private static void addUnit(List<LegalUnit> units, Entry entry, String label, List<Paragraph> paragraphs) {
		if (!paragraphs.isEmpty()) {
			units.add(new LegalUnit(label, paragraphs, entry.lawTag(CorpusReview.plain(label))));
		}
	}

	/** The first row has the column names, the second the letters A, B, C. */
	private static List<Paragraph> tableRows(Element table) {
		List<Element> rows = table.select("tr");
		List<String> names = rows.getFirst().select("td").eachText();
		List<Paragraph> paragraphs = new ArrayList<>();
		for (Element row : rows.subList(2, rows.size())) {
			List<String> cells = row.select("td").eachText();
			List<String> described = new ArrayList<>();
			for (int column = 0; column < cells.size(); column++) {
				String cell = (column == 0) ? cells.get(column).replaceFirst("\\.$", "") : cells.get(column);
				described.add(names.get(column).strip() + ": " + cell);
			}
			paragraphs.add(new Paragraph(Paragraph.Kind.TABLE_ROW, String.join(" | ", described)));
		}
		return paragraphs;
	}

}
