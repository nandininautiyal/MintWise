package com.mintwise.llm;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import reactor.core.publisher.Flux;

/**
 * An {@link LlmClient} for tests: no model, no network, same answers every time.
 * <ul>
 * <li>Embeddings: 1024 numbers made from a SHA-256 hash of the text, scaled to length 1 like real
 * embeddings. The same text always gives the same vector, on every machine; different texts give
 * different vectors. They carry no meaning: "tax" and "taxes" are not close.</li>
 * <li>Chat: always {@link #REPLY}; streaming sends it word by word.</li>
 * </ul>
 * Lives in mintwise-llm's test sources and is shared through the module's test-jar, so
 * assistant-service's tests can use it while it never reaches a production jar.
 */
public class FakeLlmClient implements LlmClient {

	public static final int DIMENSIONS = 1024;

	public static final String REPLY = "This is a fixed reply from FakeLlmClient.";

	public static final ModelNames MODEL_NAMES = new ModelNames("fake-chat", "fake-embedding");

	@Override
	public List<float[]> embedDocuments(List<String> documents) {
		return documents.stream().map(FakeLlmClient::vectorOf).toList();
	}

	/** No query prefix: the fake has no model that would need one. */
	@Override
	public float[] embedQuery(String question) {
		return vectorOf(question);
	}

	@Override
	public String chat(ChatPrompt prompt) {
		return REPLY;
	}

	@Override
	public Flux<String> streamChat(ChatPrompt prompt) {
		// "This " "is " "a " ... "FakeLlmClient." : joined again, they give REPLY.
		List<String> pieces = new ArrayList<>();
		String[] words = REPLY.split(" ");
		for (int i = 0; i < words.length; i++) {
			pieces.add((i < words.length - 1) ? words[i] + " " : words[i]);
		}
		return Flux.fromIterable(pieces);
	}

	@Override
	public ModelNames modelNames() {
		return MODEL_NAMES;
	}

	/**
	 * Hash the text, use the first 8 bytes of the hash as the seed of java.util.Random (whose
	 * number sequence for a given seed is fixed by its Javadoc), draw 1024 numbers between -1 and 1,
	 * then divide by the vector's length so it has length 1.
	 */
	static float[] vectorOf(String text) {
		long seed = ByteBuffer.wrap(sha256(text)).getLong();
		Random random = new Random(seed);
		float[] vector = new float[DIMENSIONS];
		double sumOfSquares = 0;
		for (int i = 0; i < DIMENSIONS; i++) {
			vector[i] = random.nextFloat() * 2 - 1;
			sumOfSquares += (double) vector[i] * vector[i];
		}
		float length = (float) Math.sqrt(sumOfSquares);
		for (int i = 0; i < DIMENSIONS; i++) {
			vector[i] /= length;
		}
		return vector;
	}

	private static byte[] sha256(String text) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Every Java runtime has SHA-256", e);
		}
	}

}
