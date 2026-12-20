package com.mintwise.money.transactions.domain;

/**
 * The {@code categories.kind} column (V1): what a category means for the monthly summary.
 * <ul>
 * <li>{@code SPEND}: money spent (rent, food, shopping...).</li>
 * <li>{@code INCOME}: money earned (salary).</li>
 * <li>{@code TRANSFER}: money moved, not spent (investments, transfers to people).</li>
 * </ul>
 */
public enum CategoryKind {

	SPEND, INCOME, TRANSFER

}
