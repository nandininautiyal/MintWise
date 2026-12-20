package com.mintwise.money.imports.domain;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.imports.infra.IdempotencyKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The mechanics of an idempotency key: hash the request, take the lock, find or store the
 * response (LLD Section 5). The caller decides what the request actually does.
 * <p>
 * {@code Propagation.MANDATORY}: every method must run inside a transaction the caller already
 * opened, and throws if there is none. The lock is released when the transaction ends, so locking
 * outside the caller's transaction would protect nothing; this makes that mistake fail loudly.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class IdempotencyService {

	/** How long a key is remembered. The cleanup job deletes it some time after this. */
	static final Duration RETENTION = Duration.ofDays(7);

	private final IdempotencyKeyRepository keys;

	private final JsonMapper jsonMapper;

	public IdempotencyService(IdempotencyKeyRepository keys, JsonMapper jsonMapper) {
		this.keys = keys;
		this.jsonMapper = jsonMapper;
	}

	/**
	 * SHA-256 (hex) of the request, serialised to JSON again from the parsed record. Hashing the
	 * parsed request rather than the raw bytes means two bodies that differ only in spacing or key
	 * order count as the same request, which they are.
	 */
	@Transactional(propagation = Propagation.SUPPORTS)
	public String requestHash(Object request) {
		return HexFormat.of().formatHex(sha256(jsonMapper.writeValueAsBytes(request)));
	}

	/**
	 * Takes the advisory lock for this key, for the rest of the current transaction.
	 * @throws IdempotencyInProgressException (409) if another request holds it right now
	 */
	public void lock(UUID userId, String idemKey) {
		if (!keys.tryLock(lockKey(userId, idemKey))) {
			throw new IdempotencyInProgressException();
		}
	}

	/**
	 * The response stored for this key, if there is one. Call only while holding {@link #lock}.
	 * <p>
	 * The stored JSON is read back into {@code responseType} rather than returned as text: JSONB
	 * reorders object keys, so the raw text would not match the first response byte for byte.
	 * @throws IdempotencyKeyReusedException (422) if the key was used with a different request
	 */
	public <T> Optional<T> findStoredResponse(UUID userId, String idemKey, String requestHash,
			Class<T> responseType) {
		Optional<StoredResponse> stored = keys.find(userId, idemKey);
		if (stored.isEmpty()) {
			return Optional.empty();
		}
		if (!stored.get().requestHash().equals(requestHash)) {
			throw new IdempotencyKeyReusedException();
		}
		return Optional.of(jsonMapper.readValue(stored.get().body(), responseType));
	}

	/**
	 * Saves the response under the key, in the current transaction: it is committed together with
	 * the work it describes, or not at all. Only successful responses are stored; an error rolls
	 * the whole transaction back, so the caller can fix the problem and retry with the same key.
	 */
	public void store(UUID userId, String idemKey, String requestHash, int status, Object response) {
		Instant now = Instant.now();
		String body = jsonMapper.writeValueAsString(response);
		keys.insert(userId, idemKey, new StoredResponse(requestHash, status, body), now, now.plus(RETENTION));
	}

	/**
	 * The advisory lock's number for (user, key). Postgres advisory locks are identified by one
	 * 64-bit number, so we take the first 8 bytes of SHA-256("userId:key"). Two different keys
	 * share a number with a chance of about 1 in 2^64, and even then the only effect is a needless
	 * 409 that the caller retries.
	 */
	public static long lockKey(UUID userId, String idemKey) {
		byte[] hash = sha256((userId + ":" + idemKey).getBytes(StandardCharsets.UTF_8));
		return ByteBuffer.wrap(hash).getLong();
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		}
		catch (NoSuchAlgorithmException ex) {
			// Every Java runtime must provide SHA-256, so this cannot happen.
			throw new IllegalStateException(ex);
		}
	}

}
