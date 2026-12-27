package com.mintwise.assistant.knowledge.domain;

/**
 * One downloaded file of sources.yaml: where the text comes from, and whether we may reuse it.
 *
 * @param licenceNote what the publisher's reuse policy says, with its URL
 */
public record Source(String id, String publisher, String title, String baseUrl, String licenceNote,
		boolean reuseAllowed) {
}
