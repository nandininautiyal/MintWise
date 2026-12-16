package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Task 3: GET /api/v1/me and PUT /api/v1/me/profile against a real Postgres, with V1 applied by
 * Flyway. Every test signs in as a brand-new random subject, so tests never share users.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class MeIntegrationTest {

	private static final String PUNE_PROFILE = """
			{"displayName":"Asha","birthYear":2001,"city":"Pune","incomeBand":"L5_10","riskComfort":"MEDIUM","version":%d}
			""";

	@Autowired
	private MockMvc mockMvc;

	/** Plain SQL, to check what is really in the table rather than trusting the API. */
	@Autowired
	private JdbcClient jdbc;

	// ---- GET /me ----

	@Test
	void firstGetMeCreatesTheUser() throws Exception {
		String subject = newSubject();
		String token = DevTokens.userToken(mockMvc, subject);
		assertThat(countUsersWithSubject(subject)).isZero();

		getMe(token).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").isNotEmpty())
			.andExpect(jsonPath("$.displayName").value(nullValue()))
			.andExpect(jsonPath("$.city").value(nullValue()))
			.andExpect(jsonPath("$.createdAt").isNotEmpty())
			.andExpect(jsonPath("$.version").value(0));

		assertThat(countUsersWithSubject(subject)).isEqualTo(1);
	}

	@Test
	void secondGetMeReturnsTheSameUser() throws Exception {
		String subject = newSubject();
		String token = DevTokens.userToken(mockMvc, subject);

		String firstId = idOf(getMe(token));
		String secondId = idOf(getMe(token));

		assertThat(secondId).isEqualTo(firstId);
		assertThat(countUsersWithSubject(subject)).isEqualTo(1);
	}

	@Test
	void getMeWithoutTokenGives401() throws Exception {
		mockMvc.perform(get("/api/v1/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	// ---- PUT /me/profile ----

	@Test
	void putProfileSavesItAndIncrementsVersion() throws Exception {
		String token = DevTokens.userToken(mockMvc, newSubject());
		getMe(token).andExpect(jsonPath("$.version").value(0));

		putProfile(token, PUNE_PROFILE.formatted(0)).andExpect(status().isOk())
			.andExpect(jsonPath("$.displayName").value("Asha"))
			.andExpect(jsonPath("$.birthYear").value(2001))
			.andExpect(jsonPath("$.city").value("Pune"))
			.andExpect(jsonPath("$.incomeBand").value("L5_10"))
			.andExpect(jsonPath("$.riskComfort").value("MEDIUM"))
			.andExpect(jsonPath("$.version").value(1));

		// Read back through a fresh request: it really was saved.
		getMe(token).andExpect(jsonPath("$.city").value("Pune")).andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void putProfileReplacesFieldsLeftOut() throws Exception {
		String token = DevTokens.userToken(mockMvc, newSubject());
		getMe(token);
		putProfile(token, PUNE_PROFILE.formatted(0)).andExpect(status().isOk());

		putProfile(token, "{\"displayName\":\"Asha\",\"version\":1}").andExpect(status().isOk())
			.andExpect(jsonPath("$.displayName").value("Asha"))
			.andExpect(jsonPath("$.city").value(nullValue()))
			.andExpect(jsonPath("$.version").value(2));
	}

	@Test
	void staleVersionGives409AndKeepsTheNewerProfile() throws Exception {
		String token = DevTokens.userToken(mockMvc, newSubject());
		getMe(token);
		putProfile(token, PUNE_PROFILE.formatted(0)).andExpect(status().isOk()); // now version 1

		// A second tab still holding version 0 tries to save.
		putProfile(token, "{\"city\":\"Delhi\",\"version\":0}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("VERSION_CONFLICT"))
			.andExpect(jsonPath("$.correlationId").isNotEmpty());

		getMe(token).andExpect(jsonPath("$.city").value("Pune")).andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void invalidProfileGives400ListingEachBadField() throws Exception {
		String token = DevTokens.userToken(mockMvc, newSubject());
		String tooLongName = "x".repeat(81);

		putProfile(token, "{\"displayName\":\"" + tooLongName + "\",\"birthYear\":1800}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("displayName", "birthYear", "version")));
	}

	@Test
	void unknownIncomeBandGives400() throws Exception {
		String token = DevTokens.userToken(mockMvc, newSubject());

		putProfile(token, "{\"incomeBand\":\"VERY_RICH\",\"version\":0}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// ---- isolation between users ----

	@Test
	void usersCannotSeeOrChangeEachOthersProfiles() throws Exception {
		String tokenA = DevTokens.userToken(mockMvc, newSubject());
		String tokenB = DevTokens.userToken(mockMvc, newSubject());
		String idA = idOf(getMe(tokenA));
		putProfile(tokenA, PUNE_PROFILE.formatted(0)).andExpect(status().isOk());

		// B is a different user and sees none of A's data.
		getMe(tokenB).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(not(idA)))
			.andExpect(jsonPath("$.displayName").value(nullValue()))
			.andExpect(jsonPath("$.city").value(nullValue()));

		// B's update changes only B.
		putProfile(tokenB, "{\"city\":\"Delhi\",\"version\":0}").andExpect(status().isOk());
		getMe(tokenA).andExpect(jsonPath("$.id").value(idA)).andExpect(jsonPath("$.city").value("Pune"));
	}

	// ---- helpers ----

	/** A subject no other test uses: "user-" plus a random UUID (41 characters, within 64). */
	private static String newSubject() {
		return "user-" + UUID.randomUUID();
	}

	private ResultActions getMe(String token) throws Exception {
		return mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private ResultActions putProfile(String token, String json) throws Exception {
		return mockMvc.perform(put("/api/v1/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private static String idOf(ResultActions result) throws Exception {
		String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

	private long countUsersWithSubject(String subject) {
		return jdbc.sql("SELECT count(*) FROM users WHERE auth_subject = ?")
			.param(subject)
			.query(Long.class)
			.single();
	}

}
