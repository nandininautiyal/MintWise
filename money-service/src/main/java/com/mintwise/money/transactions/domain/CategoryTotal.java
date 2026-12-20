package com.mintwise.money.transactions.domain;

/**
 * One category's net total for a month, and for the 3 months before it.
 * <p>
 * "Net" means signed by the category's natural direction: for SPEND and TRANSFER categories a
 * DEBIT counts + and a CREDIT (a refund, money coming back) counts −; for INCOME it is the other
 * way round. So both values can be negative, for example a month where refunds beat purchases.
 * @param monthPaise net total in the requested month
 * @param previousPaise net total over the 3 months before it, added together
 */
public record CategoryTotal(String code, String label, CategoryKind kind, long monthPaise, long previousPaise) {
}
