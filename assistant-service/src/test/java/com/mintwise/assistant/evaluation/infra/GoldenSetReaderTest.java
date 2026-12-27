package com.mintwise.assistant.evaluation.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mintwise.assistant.evaluation.domain.GoldenEntry;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Place;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Regime;
import com.mintwise.assistant.evaluation.domain.KeyFact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.BindException;

class GoldenSetReaderTest {

	@TempDir
	private Path folder;

	@Test
	void readsAnEntry() throws IOException {
		assertThat(read("{ id: a, question: \"Q?\", kind: ANSWERABLE, expected: [{ entry: E, unit: \"1\" }], key-facts: [\"4%\"], verified: true }"))
			.containsExactly(new GoldenEntry("a", "Q?", Kind.ANSWERABLE, List.of(new Place("E", "1")), List.of(KeyFact.of("4%")),
					null, null, null, true));
	}

	@Test
	void readsAlternativesNextToAPlainFactAndTheRegime() throws IOException {
		GoldenEntry entry = read("{ id: a, question: \"Q?\", key-facts: [{ any-of: [\"seven\", \"8 years\"] }, \"Rs. 1,000\"], must-mention-regime: OLD, verified: false }")
			.getFirst();
		assertThat(entry.keyFacts()).containsExactly(new KeyFact(List.of("seven", "8 years")), KeyFact.of("Rs. 1,000"));
		assertThat(entry.mustMentionRegime()).isEqualTo(Regime.OLD);
	}

	@Test
	void anUnknownFieldIsAnError() {
		assertThatThrownBy(() -> read("{ id: a, question: \"Q?\", key-fact: [\"4%\"], verified: false }"))
			.isInstanceOf(BindException.class);
	}

	private List<GoldenEntry> read(String entry) throws IOException {
		Path file = folder.resolve("golden.yaml");
		Files.writeString(file, "golden:\n  entries:\n    - " + entry + "\n");
		return GoldenSetReader.read(file);
	}

}
