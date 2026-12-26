package com.mintwise.assistant.knowledge.domain;

/**
 * Estimates how many tokens the embedding model sees, without calling the model. Pure Java, no Spring.
 * <p>
 * The model's tokenizer keeps common words whole, cuts long words into pieces, and gives every digit
 * its own token. So: a word costs 1 token, plus 1 for every further {@value #LETTERS_PER_EXTRA_TOKEN}
 * letters after the first {@value #LETTERS_IN_FIRST_TOKEN}; every digit and every other character
 * costs 1. The two numbers were fitted on 20 chunks; TokenEstimateAccuracyTest measures the error on 20
 * others.
 */
public final class TokenEstimator {

	static final int LETTERS_IN_FIRST_TOKEN = 8;

	static final int LETTERS_PER_EXTRA_TOKEN = 6;

	private TokenEstimator() {
		// static helper only
	}

	public static int estimate(String text) {
		int tokens = 0;
		int position = 0;
		while (position < text.length()) {
			char c = text.charAt(position);
			if (Character.isLetter(c)) {
				int start = position;
				while (position < text.length() && Character.isLetter(text.charAt(position))) {
					position++;
				}
				tokens += tokensInWord(position - start);
			}
			else {
				if (!Character.isWhitespace(c)) {
					tokens++;
				}
				position++;
			}
		}
		return tokens;
	}

	private static int tokensInWord(int letters) {
		int extraLetters = Math.max(0, letters - LETTERS_IN_FIRST_TOKEN);
		return 1 + (extraLetters + LETTERS_PER_EXTRA_TOKEN - 1) / LETTERS_PER_EXTRA_TOKEN;
	}

}
