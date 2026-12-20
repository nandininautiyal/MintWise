package com.mintwise.money.imports.domain;

import java.util.List;
import java.util.UUID;

import com.mintwise.money.transactions.domain.NewTransaction;

/**
 * One batch of a statement, as ingestion-service sends it. The controller builds this from the
 * validated request; the service never sees the web request record.
 * @param batchNo which batch of the statement this is (1, 2, 3...)
 */
public record ImportBatch(UUID statementId, int batchNo, List<NewTransaction> transactions) {
}
