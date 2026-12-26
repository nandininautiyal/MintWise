package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.LawTag;
import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Correction;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.EntryType;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Exclusion;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.LawOverride;
import org.junit.jupiter.api.Test;

class CorpusReviewTest {

	private static final ParsedDocument DOCUMENT = new ParsedDocument("S1", "Section 1", "Act > Section 1",
			List.of(unit("(1)", "Amount = 1 A 2"), unit("(2)", "Limit: 100"), unit("(3)", "Wrong")));

	@Test
	void keepsExactlyWhatIsAskedFor() {
		assertThat(labels(review(List.of(), List.of()), entry(List.of("1", "3"), List.of()))).containsExactly("(1)", "(3)");
	}

	@Test
	void leavesOutExcludedUnits() {
		assertThat(labels(review(List.of(exclusion("S1", "3")), List.of()), entry(List.of(), List.of())))
			.containsExactly("(1)", "(2)");
	}

	@Test
	void appliesACorrectionOnlyInItsUnit() {
		ParsedDocument result = review(List.of(), List.of(correction("1", "1 A 2"))).apply(entry(List.of(), List.of()),
				DOCUMENT);

		assertThat(result.units()).flatExtracting(LegalUnit::paragraphs)
			.extracting(Paragraph::text)
			.containsExactly("Amount = ½ A", "Limit: 100", "Wrong");
	}

	@Test
	void marksAmountsToCheckByEye() {
		ParsedDocument result = review(List.of(), List.of()).apply(entry(List.of(), List.of("Limit")), DOCUMENT);

		assertThat(result.units()).flatExtracting(LegalUnit::paragraphs)
			.extracting(Paragraph::kind)
			.containsExactly(Paragraph.Kind.TEXT, Paragraph.Kind.RATE_ROW, Paragraph.Kind.TEXT);
	}

	@Test
	void aDecisionThatDoesNotMatchTheTextIsAnError() {
		assertFails(review(List.of(), List.of()), entry(List.of("1", "15"), List.of()), "found only [1, 2, 3]");
		assertFails(review(List.of(exclusion("S1", "9")), List.of()), entry(List.of(), List.of()), "found only [1, 2, 3]");
		assertFails(review(List.of(exclusion("S1", "3")), List.of()), entry(List.of("3"), List.of()),
				"both keeps and excludes");
		assertFails(review(List.of(), List.of(correction("2", "1 A 2"))), entry(List.of(), List.of()), "0 paragraphs");
		assertFails(review(List.of(), List.of()), entry(List.of(), List.of("Rebate")), "was not found");
	}

	@Test
	void anOverrideForAUnitThatIsNotKeptIsAnError() {
		Entry entry = new Entry("S1", "file", 1, EntryType.SECTION, "Section 1", "Title", "Act", Law.ITA_2025, "2026-27",
				"test", "1", null, null, List.of("1"), null, null, List.of(new LawOverride("2", Law.ITA_1961, "2025-26")));

		assertFails(review(List.of(), List.of()), entry, "law-overrides names [2]");
	}

	@Test
	void anUnknownEntryIdIsAnError() {
		assertThatThrownBy(() -> review(List.of(exclusion("S99", "1")), List.of())).isInstanceOf(CorpusException.class)
			.hasMessageContaining("S99");
	}

	private static void assertFails(CorpusReview review, Entry entry, String message) {
		assertThatThrownBy(() -> review.apply(entry, DOCUMENT)).isInstanceOf(CorpusException.class)
			.hasMessageContaining(message);
	}

	private static List<String> labels(CorpusReview review, Entry entry) {
		return review.apply(entry, DOCUMENT).units().stream().map(LegalUnit::label).toList();
	}

	private static CorpusReview review(List<Exclusion> exclusions, List<Correction> corrections) {
		return new CorpusReview(new CorpusProperties(Path.of("unused"), List.of(),
				List.of(entry(List.of(), List.of())), exclusions, corrections));
	}

	private static Entry entry(List<String> keep, List<String> checkByEye) {
		return new Entry("S1", "file", 1, EntryType.SECTION, "Section 1", "Title", "Act", Law.ITA_2025, "2026-27", "test",
				"1", null, null, keep, null, checkByEye, List.of());
	}

	private static Exclusion exclusion(String entry, String unit) {
		return new Exclusion(entry, unit, "test");
	}

	private static Correction correction(String unit, String original) {
		return new Correction("S1", unit, original, "½ A", "test");
	}

	private static LegalUnit unit(String label, String text) {
		return new LegalUnit(label, List.of(Paragraph.text(text)), new LawTag(Law.ITA_2025, "2026-27"));
	}

}
