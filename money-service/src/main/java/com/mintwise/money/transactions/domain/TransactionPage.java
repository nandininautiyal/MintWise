package com.mintwise.money.transactions.domain;

import java.util.List;

/**
 * One page of transactions, newest first.
 * @param nextCursor pass this back to get the next page; null on the last page
 */
public record TransactionPage(List<TransactionView> items, String nextCursor) {
}
