package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.EntryType;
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

	/** The id is the document's key in the database. */
	@Test
	void twoEntriesWithTheSameIdAreRefused() {
		assertThatThrownBy(() -> reader(entry("RULE-1"), entry("RULE-1")).read("rule")).isInstanceOf(CorpusException.class)
			.hasMessageContaining("two entries with the id RULE-1");
	}

	private static Entry entry(String id) {
		return new Entry(id, "rule", null, EntryType.HTML_RULE, "Rule 1", "Title", "Rules", Law.ITA_2025, "2026-27",
				"Test data", null, null, null, null, null, null, null);
	}

	private CorpusReader reader(Entry... entries) {
		SourceFile file = new SourceFile("rule", "rule.html", "Rule", "https://example.org/rule", "0".repeat(64),
				LocalDate.of(2026, 12, 26), "Publisher", "Free to reuse", true, null);
		return new CorpusReader(new CorpusProperties(rawDir, List.of(file), List.of(entries), List.of(), List.of()));
	}

}
