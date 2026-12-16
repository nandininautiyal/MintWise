package com.mintwise.money.transactions.domain;

/**
 * Which way the money moved. Amounts are always positive; this gives the sign, so sums never
 * suffer from a stray minus.
 */
public enum Direction {
	/** Money left the account. */
	DEBIT,
	/** Money came into the account. */
	CREDIT
}
