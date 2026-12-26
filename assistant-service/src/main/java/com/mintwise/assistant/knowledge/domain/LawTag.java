package com.mintwise.assistant.knowledge.domain;

/**
 * Which law a text is about, and for income of which year. Search filters on it, so an answer never
 * mixes the two Acts.
 *
 * @param taxYear the year the income was earned, for example "2026-27"; null if the text isn't about one
 *        particular year. For the 1961 Act, "2025-26" means assessment year 2026-27.
 */
public record LawTag(Law law, String taxYear) {

	public enum Law {
		/** Income-tax Act, 2025: income from 1 April 2026. */
		ITA_2025,
		/** Income-tax Act, 1961: income up to 31 March 2026. */
		ITA_1961,
		/** Not about one of these Acts. */
		NONE
	}

}
