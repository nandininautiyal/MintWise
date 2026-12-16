package com.mintwise.money.transactions.domain;

/**
 * Who decided a transaction's category. Kept so we can show it, measure the categoriser, and
 * never let an automatic step overwrite a choice the user made.
 */
public enum CategorySource {
	/** The user picked it (PATCH /transactions/{id}). Always wins. */
	USER,
	/** The user's saved rule for this merchant (merchant_overrides). */
	OVERRIDE,
	/** Known merchant list, e.g. "Swiggy" means FOOD_DELIVERY. */
	DICTIONARY,
	/** A keyword or pattern rule. */
	RULE,
	/** Suggested by the language model. */
	LLM,
	/** Nothing matched, so OTHER. */
	DEFAULT
}
