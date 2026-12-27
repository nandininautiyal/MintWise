package com.mintwise.assistant.knowledge.domain;

import java.time.LocalDate;

/**
 * One entry of sources.yaml, read from its file: the clean text, plus what a citation needs.
 *
 * @param entryKey the entry's id in sources.yaml, for example "ITA2025-S202". It stays the same when the
 *        file, page or title changes, so a later ingest finds the document stored before.
 * @param url the source file, with "#page=N" for a PDF. Not unique: sections can start on the same page.
 * @param lawTag default for its chunks; each chunk has its own
 */
public record SourceDocument(String entryKey, String title, String url, LawTag lawTag, LocalDate downloadedOn,
		ParsedDocument text) {
}
