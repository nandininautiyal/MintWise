package com.mintwise.llm;

import java.util.List;

import reactor.core.publisher.Flux;

/**
 * The only way MintWise code talks to a language model: embeddings, chat (blocking and streaming),
 * and the names of the models in use. Callers see this interface, never Ollama or Bedrock, so the
 * model provider is chosen by configuration ({@code mintwise.llm.provider}).
 * <p>
 * No Spring AI types appear here. {@link Flux} is Project Reactor, not Spring AI: it is the standard
 * Java type for "a stream of values that ends with done or an error, and can be cancelled".
 * <p>
 * Every method throws {@link ModelUnavailableException} if the model server can't be reached, the
 * model isn't installed, or it doesn't answer in time. {@link #streamChat} signals it as the Flux's
 * error instead of throwing.
 */
public interface LlmClient {

	/**
	 * Embeds texts that will be stored and searched (knowledge chunks), exactly as given.
	 * @return one vector per document, in the same order
	 */
	List<float[]> embedDocuments(List<String> documents);

	/**
	 * Embeds a user's search question. The implementation adds whatever its embedding model expects
	 * in front of a query (for Qwen3-Embedding, a one-sentence task instruction), so callers just
	 * pass the question.
	 */
	float[] embedQuery(String question);

	/** Sends one system + user prompt and waits for the whole reply. */
	String chat(ChatPrompt prompt);

	/**
	 * Sends one system + user prompt and returns the reply in pieces as the model writes them.
	 * Nothing is sent to the model until the Flux is subscribed to; cancelling the subscription
	 * (for example when the browser disconnects) stops the request.
	 */
	Flux<String> streamChat(ChatPrompt prompt);

	/** The chat and embedding models in use, for example to store with each chunk or evaluation run. */
	ModelNames modelNames();

}
