package com.mintwise.assistant.retrieval.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks the chunks that go into the prompt. On a CPU the model reads the whole prompt before its first
 * word, so the sources have a budget in tokens (measured in task A2). Pure Java, no Spring.
 */
public final class PromptBudget {

	public static final int MAX_TOKENS = 750;

	public static final int MAX_CHUNKS = 4;

	private PromptBudget() {
		// static helper only
	}

	/**
	 * Takes chunks in rank order and stops at the first one that doesn't fit. It doesn't skip ahead to a
	 * smaller one: that would put a lower-ranked chunk in the prompt instead of a better one. The top chunk
	 * is always taken, even if it is over the budget alone.
	 */
	public static List<RetrievedChunk> pack(List<RetrievedChunk> ranked) {
		List<RetrievedChunk> packed = new ArrayList<>();
		int tokens = 0;
		for (RetrievedChunk chunk : ranked) {
			boolean fits = packed.size() < MAX_CHUNKS && tokens + chunk.tokenCount() <= MAX_TOKENS;
			if (!packed.isEmpty() && !fits) {
				break;
			}
			packed.add(chunk);
			tokens += chunk.tokenCount();
		}
		return List.copyOf(packed);
	}

}
