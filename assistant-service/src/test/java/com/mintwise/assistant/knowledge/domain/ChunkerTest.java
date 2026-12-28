package com.mintwise.assistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** "tax" is one token, so a paragraph of n times "tax" has exactly n tokens. */
class ChunkerTest {

	private static final LawTag TAG = new LawTag(LawTag.Law.ITA_2025, "2026-27");

	private static final int MAX_TOKENS = 500;

	private final Chunker chunker = new Chunker(150, MAX_TOKENS);

	/** Unit sizes in tokens, each unit as one or more paragraphs, and the chunks that should come out. */
	static Stream<Arguments> documents() {
		return Stream.of(
				Arguments.of("a normal sub-section is one chunk", List.of(unit("(1)", 300)), List.of("Section 9(1)")),
				Arguments.of("two normal sub-sections stay apart", List.of(unit("(1)", 200), unit("(2)", 200)),
						List.of("Section 9(1)", "Section 9(2)")),
				Arguments.of("tiny neighbours are merged", List.of(unit("(1)", 40), unit("(2)", 40), unit("(3)", 40)),
						List.of("Section 9(1) to (3)")),
				Arguments.of("a gap in the numbers is not cited as a range", List.of(unit("(1)", 40), unit("(4)", 40)),
						List.of("Section 9(1), (4)")),
				Arguments.of("a tiny last one joins the one before", List.of(unit("(1)", 300), unit("(2)", 30)),
						List.of("Section 9(1) to (2)")),
				Arguments.of("a tiny one stays alone if it doesn't fit", List.of(unit("(1)", 470), unit("(2)", 60)),
						List.of("Section 9(1)", "Section 9(2)")),
				Arguments.of("a long one is split between clauses", List.of(unit("(1)", 200, 200, 200, 200)),
						List.of("Section 9(1)", "Section 9(1)")),
				Arguments.of("a short section without sub-sections", List.of(unit("", 50)), List.of("Section 9")),
				Arguments.of("text before (1) takes the label of (1)", List.of(unit("", 20), unit("(1)", 30)),
						List.of("Section 9(1)")));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("documents")
	void cutsIntoTheExpectedChunks(String name, List<LegalUnit> units, List<String> expectedRefs) {
		List<Chunk> chunks = chunker.chunk(document(units));

		assertThat(chunks).extracting(Chunk::sectionRef).isEqualTo(expectedRefs);
		assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.tokenCount()).isLessThanOrEqualTo(MAX_TOKENS));
		assertNothingLost(units, chunks);
	}

	@Test
	void splitPartsHaveSimilarSizes() {
		int[] clauses = new int[12];
		Arrays.fill(clauses, 50);

		List<Chunk> chunks = chunker.chunk(document(List.of(unit("(1)", clauses))));

		assertThat(chunks).hasSize(2).allSatisfy(chunk -> assertThat(chunk.tokenCount()).isBetween(280, 340));
	}

	@Test
	void aLeadInStaysWithTheClausesAfterIt() {
		LegalUnit unit = new LegalUnit("(1)", List.of(Paragraph.text(tokens(290)), Paragraph.text("without any deduction under—"),
				Paragraph.text(tokens(290))), TAG);

		List<Chunk> chunks = chunker.chunk(document(List.of(unit)));

		assertThat(chunks).hasSize(2);
		assertThat(chunks.get(1).body()).startsWith("without any deduction under—");
	}

	@Test
	void aTooLongParagraphIsSplitBetweenSentencesButNotAfterSlNo() {
		String sentence = tokens(100) + " under Sl. No. 4; or ";
		LegalUnit unit = new LegalUnit("(1)", List.of(Paragraph.text(sentence.repeat(7).strip())), TAG);

		List<Chunk> chunks = chunker.chunk(document(List.of(unit)));

		assertThat(chunks).hasSizeGreaterThan(1);
		assertThat(chunks).allSatisfy(chunk -> {
			assertThat(chunk.tokenCount()).isLessThanOrEqualTo(MAX_TOKENS);
			assertThat(chunk.body().lines()).allSatisfy(line -> assertThat(line).startsWith("tax").endsWith("4; or"));
		});
	}

	@Test
	void unitsAboutDifferentLawsAreNeverMerged() {
		LawTag oldLaw = new LawTag(LawTag.Law.ITA_1961, "2025-26");
		List<LegalUnit> units = List.of(unit("(1)", 40), new LegalUnit("(2)", List.of(Paragraph.text(tokens(40))), oldLaw),
				unit("(3)", 40));

		assertThat(chunker.chunk(document(units))).extracting(Chunk::lawTag).containsExactly(TAG, oldLaw, TAG);
	}

	@Test
	void headingPathAndRateTableAreKept() {
		LegalUnit unit = new LegalUnit("(1)", List.of(new Paragraph(Paragraph.Kind.RATE_ROW, "Rate of tax: 5%")), TAG);

		Chunk chunk = chunker.chunk(document(List.of(unit))).getFirst();

		assertThat(chunk.headingPath()).isEqualTo("Act > Section 9: Title > (1)");
		assertThat(chunk.textToEmbed()).isEqualTo("Act > Section 9: Title > (1)\nRate of tax: 5%");
		assertThat(chunk.rateTable()).isTrue();
	}

	@Test
	void aSmallerSizeGivesSmallerChunksThatStillCiteTheSameUnit() {
		List<LegalUnit> units = List.of(unit("(1)", 100, 100, 100, 100), unit("(2)", 120));

		List<Chunk> chunks = new Chunker(100, 250).chunk(document(units));

		assertThat(chunks).extracting(Chunk::sectionRef).containsExactly("Section 9(1)", "Section 9(1)", "Section 9(2)");
		assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.tokenCount()).isLessThanOrEqualTo(250));
		assertNothingLost(units, chunks);
	}

	@Test
	void aSentenceAboveTheMaximumStaysWhole() {
		List<Chunk> chunks = new Chunker(100, 250).chunk(document(List.of(unit("(1)", 300))));

		assertThat(chunks).hasSize(1);
		assertThat(chunks.getFirst().tokenCount()).isGreaterThan(250);
	}

	@ParameterizedTest
	@CsvSource({ "0, 500", "500, 500", "500, 150" })
	void refusesSizesThatMakeNoSense(int minTokens, int maxTokens) {
		assertThatThrownBy(() -> new Chunker(minTokens, maxTokens)).isInstanceOf(IllegalArgumentException.class);
	}

	private static void assertNothingLost(List<LegalUnit> units, List<Chunk> chunks) {
		List<String> before = new ArrayList<>();
		units.forEach(unit -> unit.paragraphs().forEach(paragraph -> before.add(paragraph.text())));
		assertThat(chunks.stream().flatMap(chunk -> chunk.body().lines())).containsExactlyElementsOf(before);
	}

	private static ParsedDocument document(List<LegalUnit> units) {
		return new ParsedDocument("S9", "Section 9", "Act > Section 9: Title", units);
	}

	private static LegalUnit unit(String label, int... paragraphTokens) {
		return new LegalUnit(label, Arrays.stream(paragraphTokens).mapToObj(n -> Paragraph.text(tokens(n))).toList(), TAG);
	}

	private static String tokens(int count) {
		return String.join(" ", Collections.nCopies(count, "tax"));
	}

}
