package com.mintwise.money.transactions.api;

import java.util.List;

/**
 * A page of a keyset-paginated list.
 * @param nextCursor send this as {@code ?cursor=} to get the next page, with the same filters;
 * null when there are no more pages
 */
public record PageResponse<T>(List<T> items, String nextCursor) {
}
