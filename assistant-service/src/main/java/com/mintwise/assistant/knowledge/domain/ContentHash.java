package com.mintwise.assistant.knowledge.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * SHA-256 of everything we store in a document's chunks, not only the text. So a corrected law tag or
 * heading in sources.yaml, or a change in the {@link Chunker}, also counts as a change. Pure Java, no
 * Spring.
 */
public final class ContentHash {

	private ContentHash() {
		// static helper only
	}

	public static String of(List<Chunk> chunks) {
		MessageDigest digest = sha256();
		for (Chunk chunk : chunks) {
			add(digest, chunk.sectionRef());
			add(digest, chunk.headingPath());
			add(digest, chunk.body());
			add(digest, chunk.lawTag().law().name());
			add(digest, chunk.lawTag().taxYear());
			add(digest, String.valueOf(chunk.tokenCount()));
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	/** The length goes in front, so "ab" + "c" and "a" + "bc" give different hashes. */
	private static void add(MessageDigest digest, String value) {
		String text = (value != null) ? value : "";
		digest.update((text.length() + ":" + text).getBytes(StandardCharsets.UTF_8));
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Every Java runtime has SHA-256", ex);
		}
	}

}
