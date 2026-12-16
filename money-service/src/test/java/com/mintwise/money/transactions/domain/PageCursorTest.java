package com.mintwise.money.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;

import com.mintwise.common.error.ValidationFailedException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class PageCursorTest {

	@Test
	void encodeThenDecodeGivesTheSameCursor() {
		PageCursor cursor = new PageCursor(LocalDate.of(2026, 11, 28), UUID.randomUUID());

		String encoded = cursor.encode();

		assertThat(encoded).doesNotContain("=", "+", "/"); // safe in a URL as-is
		assertThat(PageCursor.decode(encoded)).isEqualTo(cursor);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "!!!not base64!!!", "2026-11-28|" + "x", "no separator", "2026-13-40|00000000-0000-0000-0000-000000000000" })
	void anythingElseIsRejectedAs400(String plainOrGarbage) {
		// Encode the test value, so we test the parsing, not only the Base64 step.
		String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(plainOrGarbage.getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> PageCursor.decode(encoded)).isInstanceOf(ValidationFailedException.class);
	}

	@Test
	void invalidBase64IsRejectedAs400() {
		assertThatThrownBy(() -> PageCursor.decode("***")).isInstanceOf(ValidationFailedException.class);
	}

}
