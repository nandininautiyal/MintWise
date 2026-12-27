package com.mintwise.assistant.retrieval.domain;

import static com.mintwise.assistant.retrieval.domain.TestChunks.chunk;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PromptBudgetTest {

	/** Both columns are chunk sizes in tokens, in rank order. */
	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			# case,                                       ranked,               packed
			nothing found,                                '',                   ''
			all fit,                                      300 200,              300 200
			exactly the budget,                           400 350,              400 350
			one token over the budget,                    400 351,              400
			at most 4 chunks,                             100 100 100 100 100,  100 100 100 100
			the top one always goes in,                   900 100,              900
			no skipping ahead to a smaller chunk,         400 400 50,           400
			""")
	void packs(String name, String ranked, String packed) {
		String[] sizes = ranked.isBlank() ? new String[0] : ranked.split(" ");
		List<RetrievedChunk> chunks = Arrays.stream(sizes).map(size -> chunk("any", Integer.parseInt(size))).toList();

		assertThat(PromptBudget.pack(chunks).stream()
			.map(chunk -> String.valueOf(chunk.tokenCount()))
			.collect(Collectors.joining(" "))).isEqualTo(packed);
	}

}
