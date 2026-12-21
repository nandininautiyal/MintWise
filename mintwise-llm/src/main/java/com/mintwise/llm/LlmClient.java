package com.mintwise.llm;

/**
 * The only way MintWise code talks to a language model: chat (blocking and streaming), embeddings,
 * and the name of the model in use. Callers see this interface, never Ollama or Bedrock, so the
 * model provider is chosen by configuration.
 * <p>
 * Placeholder for task A0: it has no methods and no implementation yet. Task A1 adds the methods
 * together with the Ollama implementation and a fake for tests (docs/lld-assistant.md, Section 3).
 */
public interface LlmClient {

}
