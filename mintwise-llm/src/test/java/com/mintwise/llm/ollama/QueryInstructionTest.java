package com.mintwise.llm.ollama;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The format must match Qwen3-Embedding's own exactly ("Instruct: {task}\nQuery:{query}"), character
 * for character: the model was trained on it, and a different format weakens the search.
 */
class QueryInstructionTest {

	// The model card's own example task, so the first row reproduces the model card's string exactly.
	private static final String MODEL_CARD_TASK = "Given a web search query, retrieve relevant passages that answer the query";

	@Test
	void reproducesTheModelCardExample() {
		// From huggingface.co/Qwen/Qwen3-Embedding-0.6B: get_detailed_instruct(task, 'What is the capital of China?')
		assertThat(QueryInstruction.format(MODEL_CARD_TASK, "What is the capital of China?")).isEqualTo(
				"Instruct: Given a web search query, retrieve relevant passages that answer the query\nQuery:What is the capital of China?");
	}

	@ParameterizedTest(name = "[{index}] {1}")
	@CsvSource(delimiter = '|', textBlock = """
			# task                     | query                             | expected (\\n = newline)
			# 1. no space after "Query:", one newline before it
			Find tax rules            | What is 87A?                      | Instruct: Find tax rules\\nQuery:What is 87A?
			# 2. the question is passed through unchanged: case, spaces and punctuation kept
			Find tax rules            | '  standard   DEDUCTION?? '       | 'Instruct: Find tax rules\\nQuery:  standard   DEDUCTION?? '
			# 3. Hinglish stays as it is; only the instruction must be English
			Find tax rules            | kitna tax lagega 12 lakh pe?      | Instruct: Find tax rules\\nQuery:kitna tax lagega 12 lakh pe?
			# 4. an empty question still gets the prefix (callers validate length, not this class)
			Find tax rules            | ''                                | Instruct: Find tax rules\\nQuery:
			""")
	void formatsQueries(String task, String query, String expected) {
		assertThat(QueryInstruction.format(task, query)).isEqualTo(expected.replace("\\n", "\n"));
	}

	@Test
	void blankTaskIsRejected() {
		assertThatIllegalArgumentException().isThrownBy(() -> QueryInstruction.format(" ", "q"));
	}

	@Test
	void nullQueryIsRejected() {
		assertThatIllegalArgumentException().isThrownBy(() -> QueryInstruction.format("task", null));
	}

}
