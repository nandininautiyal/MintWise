package com.mintwise.money.transactions.infra;

import com.mintwise.money.transactions.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

/** Read access to the {@code categories} reference table; mostly {@code existsById(code)}. */
public interface CategoryRepository extends JpaRepository<Category, String> {
}
