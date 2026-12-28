package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.domain.LawTag;
import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Parses the downloaded documents and checks the numbers that must never be wrong. Skipped on a
 * machine without corpus/raw, because the files are not in Git.
 */
@EnabledIf("com.mintwise.assistant.knowledge.infra.RealCorpus#isDownloaded")
class RealCorpusTest {

	private static List<Chunk> chunks;

	@BeforeAll
	static void readCorpus() throws IOException {
		chunks = RealCorpus.chunks();
	}

	@Test
	void everyEntryGivesChunksOfTheRightSize() throws IOException {
		int maxTokens = RealCorpus.chunker().maxTokens();
		assertThat(chunks.stream().map(Chunk::documentId).distinct()).hasSize(32);
		assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.tokenCount()).isLessThanOrEqualTo(maxTokens));
	}

	@Test
	void newRegimeSlabs() {
		assertThat(body("Section 202(1)")).contains("Total income: Upto ₹ 400000 | Rate of tax: Nil",
				"Total income: From ₹ 400001 to ₹ 800000 | Rate of tax: 5%",
				"Total income: From ₹ 800001 to ₹ 1200000 | Rate of tax: 10%",
				"Total income: From ₹ 1200001 to ₹ 1600000 | Rate of tax: 15%",
				"Total income: From ₹ 1600001 to ₹ 2000000 | Rate of tax: 20%",
				"Total income: From ₹ 2000001 to ₹ 2400000 | Rate of tax: 25%",
				"Total income: Above ₹ 2400000 | Rate of tax: 30%");
	}

	@Test
	void oldRegimeSlabs() {
		assertThat(body("First Schedule, Part I-B, Paragraph A(I)")).contains("does not exceed ₹ 250000 | Rate of income-tax: Nil",
				"5% of the amount by which the total income exceeds ₹ 250000",
				"₹ 12500 plus 20% of the amount by which the total income exceeds ₹ 500000",
				"₹ 112500 plus 30% of the amount by which the total income exceeds ₹ 1000000");
	}

	@Test
	void cessAndStandardDeduction() {
		assertThat(body("Section 3(15)")).contains("Health and Education Cess", "at the rate of 4%");
		assertThat(body("Section 19(1)")).contains("Standard deduction.", "(a) ₹ 75000 or the salary",
				"(b) ₹ 50000 or the salary");
	}

	@Test
	void rebate() {
		assertThat(body("Section 156(1) to (3)")).contains("₹ 12500, whichever is less", "does not exceed ₹ 500000",
				"does not exceed twelve lakh rupees, 100% of the income-tax payable or ₹ 60000");
	}

	@Test
	void ratesToCheckByEye() {
		assertThat(chunks.stream().filter(Chunk::rateTable).map(Chunk::sectionRef)).contains("Section 19(1)",
				"Section 156(1) to (3)", "Section 202(1)");
	}

	@Test
	void theFractionInTheGratuityFormulaIsRestored() {
		assertThat(chunks).filteredOn(chunk -> chunk.sectionRef().equals("Section 19(1)"))
			.anyMatch(chunk -> chunk.body().contains("calculated as under:— Amount = ½ (A × B) where,—"));
	}

	@Test
	void answersFromThe1961ActAreTaggedSo() {
		LawTag lastYearOfThe1961Act = new LawTag(Law.ITA_1961, "2025-26");
		LawTag earlierYears = new LawTag(Law.ITA_1961, null);

		assertThat(chunks).filteredOn(chunk -> chunk.lawTag().law() != Law.ITA_2025)
			.extracting(Chunk::sectionRef, Chunk::lawTag)
			.containsExactly(tuple("Transition FAQs, Q2.22", lastYearOfThe1961Act),
					tuple("Transition FAQs, Q3.5", lastYearOfThe1961Act), tuple("Transition FAQs, Q3.8", lastYearOfThe1961Act),
					tuple("Transition FAQs, Q3.9", lastYearOfThe1961Act), tuple("Transition FAQs, Q3.10", earlierYears),
					tuple("Transition FAQs, Q4.22", lastYearOfThe1961Act),
					tuple("Transition FAQs, Q6.25", lastYearOfThe1961Act),
					tuple("Transition FAQs, Q6.26", lastYearOfThe1961Act));
		assertThat(chunks).filteredOn(chunk -> chunk.lawTag().law() == Law.ITA_2025)
			.allMatch(chunk -> "2026-27".equals(chunk.lawTag().taxYear()));
	}

	/** Bill figures are not law; the FAQs with them are excluded in sources.yaml. */
	@Test
	void nothingQuotesTheFinanceBill() {
		assertThat(chunks).noneMatch(chunk -> chunk.body().contains("Finance Bill"));
	}

	/** Footnotes quote the wording before the Finance Act, 2026. None of it may get into a chunk. */
	@Test
	void replacedWordingIsNotRead() {
		assertThat(chunks).noneMatch(chunk -> chunk.body().contains("Prior to its substitution"));
	}

	private static String body(String sectionRef) {
		return chunks.stream()
			.filter(chunk -> chunk.sectionRef().equals(sectionRef))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No chunk " + sectionRef))
			.body();
	}

}
