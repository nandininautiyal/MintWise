package com.mintwise.money.transactions.infra;

import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.transactions.domain.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Single-row access to {@code transactions}. Every read takes the user id, so one user can never
 * load another user's row: use {@link #findByIdAndUserId}, never the inherited {@code findById}.
 * <p>
 * The list screen does not use this; see {@link TransactionListQuery}.
 */
public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

	Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);

	boolean existsByUserId(UUID userId);

}
