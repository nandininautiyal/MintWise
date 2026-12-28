package com.mintwise.assistant.retrieval.domain;

/** The chunks that a search can return now, and their sizes in estimated tokens. */
public record SearchedCorpus(int chunks, int medianTokens, int maxTokens) {
}
