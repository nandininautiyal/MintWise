package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import com.mintwise.assistant.knowledge.infra.CorpusProperties.SourceFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Reading a good file is covered by DevCorpusIntegrationTest. */
class CorpusReaderTest {

	@TempDir
	private Path rawDir;

	@Test
	void aMissingFileIsNamedWithItsDownloadLink() {
		assertThatThrownBy(() -> reader().readAll()).isInstanceOf(CorpusException.class)
			.hasMessageContaining("rule.html is not in")
			.hasMessageContaining("https://example.org/rule");
	}

	@Test
	void aChangedFileIsRefused() throws IOException {
		Files.writeString(rawDir.resolve("rule.html"), "not the pinned version");

		assertThatThrownBy(() -> reader().readAll()).isInstanceOf(CorpusException.class)
			.hasMessageContaining("different SHA-256");
	}

	private CorpusReader reader() {
		SourceFile file = new SourceFile("rule", "rule.html", "Rule", "https://example.org/rule", "0".repeat(64),
				LocalDate.of(2026, 12, 26), null);
		return new CorpusReader(new CorpusProperties(rawDir, List.of(file), List.of(), List.of(), List.of()));
	}

}
