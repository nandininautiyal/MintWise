package com.mintwise.assistant.retrieval.domain;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Short names for made-up chunks: the name "a" always gives a chunk with the same id. */
final class TestChunks {

	private TestChunks() {
	}

	static RetrievedChunk chunk(String name, int tokens) {
		UUID id = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
		return new RetrievedChunk(id, name, "Section 1", "Heading", "Body", "https://example.org", tokens);
	}

	/** "a b c": three chunks, in this order. */
	static List<RetrievedChunk> ranked(String names) {
		return names.isBlank() ? List.of() : Arrays.stream(names.split(" ")).map(name -> chunk(name, 100)).toList();
	}

	static String names(List<RetrievedChunk> chunks) {
		return String.join(" ", chunks.stream().map(RetrievedChunk::entryKey).toList());
	}

}
