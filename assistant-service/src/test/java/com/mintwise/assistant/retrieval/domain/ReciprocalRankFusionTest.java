package com.mintwise.assistant.retrieval.domain;

import static com.mintwise.assistant.retrieval.domain.TestChunks.names;
import static com.mintwise.assistant.retrieval.domain.TestChunks.ranked;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReciprocalRankFusionTest {

	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			# case,                                        vector,             keyword,             fused
			nothing found,                                 '',                 '',                  ''
			one empty list keeps the order,                a b c,              '',                  a b c
			same order in both,                            a b c,              a b c,               a b c
			equal scores: the vector list goes first,      a b,                c d,                 a c b d
			in both lists beats first in one (2/62>1/61),  a b,                c b,                 b a c
			ranks 1 and 3 beat 2 and 2 (narrowly),         a b c,              c b a,               a c b
			only the best 8 stay,                          a b c d e f g h i,  '',                  a b c d e f g h
			a chunk of both lists isn't cut off,           a b c d e f g h i,  i,                   i a b c d e f g
			""")
	void fuses(String name, String vector, String keyword, String fused) {
		assertThat(names(ReciprocalRankFusion.fuse(ranked(vector), ranked(keyword)))).isEqualTo(fused);
	}

}
