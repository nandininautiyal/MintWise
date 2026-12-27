package com.mintwise.assistant.retrieval.domain;

import java.util.UUID;

/**
 * A stored chunk that search found, with what a citation and the prompt need.
 *
 * @param entryKey the document's id in sources.yaml, for example "ITA2025-S202"
 * @param sectionRef what a citation shows, for example "Section 202(1)"
 * @param url link to the source page
 * @param tokenCount estimated tokens of heading path and body
 */
public record RetrievedChunk(UUID id, String entryKey, String sectionRef, String headingPath, String body, String url,
		int tokenCount) {
}
