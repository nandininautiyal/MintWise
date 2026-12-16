package com.mintwise.money.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MerchantKeyTest {

	@ParameterizedTest
	@CsvSource(nullValues = "NULL", value = {
			"Swiggy,      swiggy",
			"'  SWIGGY ', swiggy",
			"Apollo Pharmacy, apollo pharmacy",
			"'   ',       NULL",
			"NULL,        NULL" })
	void trimsAndLowerCases(String merchant, String expectedKey) {
		assertThat(TransactionService.merchantKey(merchant)).isEqualTo(expectedKey);
	}

}
