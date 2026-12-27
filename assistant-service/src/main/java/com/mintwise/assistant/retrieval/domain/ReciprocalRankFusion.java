package com.mintwise.assistant.retrieval.domain;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Merges ranked lists into one. A chunk scores 1 / (K + rank) in every list it appears in (the first rank
 * is 1), and the scores are added up. Only ranks count, so it doesn't matter that the two searches measure
 * relevance on different scales. Pure Java, no Spring.
 */
public final class ReciprocalRankFusion {

	/** The usual value. A larger K makes the difference between rank 1 and rank 5 smaller. */
	public static final int K = 60;

	public static final int KEEP = 8;

	private ReciprocalRankFusion() {
		// static helper only
	}

	/**
	 * The best {@value #KEEP} chunks. With equal scores, the chunk that was seen first wins: the first list
	 * goes before the second, so the same input always gives the same order.
	 */
	public static List<RetrievedChunk> fuse(List<RetrievedChunk> first, List<RetrievedChunk> second) {
		Map<UUID, RetrievedChunk> chunks = new LinkedHashMap<>();
		Map<UUID, Double> scores = new LinkedHashMap<>();
		for (List<RetrievedChunk> list : List.of(first, second)) {
			for (int i = 0; i < list.size(); i++) {
				RetrievedChunk chunk = list.get(i);
				chunks.putIfAbsent(chunk.id(), chunk);
				scores.merge(chunk.id(), 1.0 / (K + i + 1), Double::sum);
			}
		}
		// Stream.sorted is stable: chunks with equal scores keep the order in which they were added.
		return chunks.values()
			.stream()
			.sorted(Comparator.comparingDouble((RetrievedChunk chunk) -> scores.get(chunk.id())).reversed())
			.limit(KEEP)
			.toList();
	}

}
