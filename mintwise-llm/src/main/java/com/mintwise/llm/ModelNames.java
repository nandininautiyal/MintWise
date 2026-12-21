package com.mintwise.llm;

/** The models an {@link LlmClient} uses, for example {@code qwen3.5:4b} and {@code qwen3-embedding:0.6b}. */
public record ModelNames(String chatModel, String embeddingModel) {
}
