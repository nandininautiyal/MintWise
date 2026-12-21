package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.mintwise.money.config.ClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Task 7: the goals endpoints against a real Postgres with V4 applied. "Today" is fixed at
 * 15 June 2026 in India (see {@link FixedClock}), so month counts and amounts are the same on
 * every run. Rates come from application-test.properties (synthetic: inflation 6%, default
 * return 4% under 1 year).
 */
@Import({ TestcontainersConfiguration.class, GoalsIntegrationTest.FixedClock.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class GoalsIntegrationTest {

	/** Replaces the real clock in this test's application context. */
	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClock {

		/** 10:00 IST on 15 June 2026. {@code @Primary}: wins over ClockConfig's clock wherever a Clock is injected. */
		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(Instant.parse("2026-06-15T04:30:00Z"), ClockConfig.INDIA);
		}

	}

	private static final String TODAY = "2026-06-15";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	// ---- create ----

	@Test
	void createGives201WithHorizonDefaultReturn() throws Exception {
		String token = newUserToken();

		String body = createGoal(token, """
				{"name":"Goa trip","targetPaise":5000000,"targetDate":"2027-03-15"}
				""")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Goa trip"))
			.andExpect(jsonPath("$.targetPaise").value(5000000))
			.andExpect(jsonPath("$.targetDate").value("2027-03-15"))
			.andExpect(jsonPath("$.savedPaise").value(0))
			// 9 months away -> under 1 year -> 400 bps in the test config
			.andExpect(jsonPath("$.assumedAnnualReturnBps").value(400))
			.andExpect(jsonPath("$.returnSetByUser").value(false))
			.andExpect(jsonPath("$.status").value("ACTIVE"))
			.andExpect(jsonPath("$.version").value(0))
			.andReturn()
			.getResponse()
			.getContentAsString();

		String id = JsonPath.read(body, "$.id");
		assertThat(jdbc.sql("SELECT status FROM goals WHERE id = ?").param(UUID.fromString(id)).query(String.class)
			.single()).isEqualTo("ACTIVE");
	}

	@Test
	void createReturnsTheLocationOfTheNewGoal() throws Exception {
		String token = newUserToken();

		ResultActions result = createGoal(token, goalJson("Laptop", 8000000, "2027-01-15", 0, null));
		String id = idOf(result.andExpect(status().isCreated()));

		result.andExpect(header().string(HttpHeaders.LOCATION, endsWith("/api/v1/goals/" + id)));
	}

	@Test
	void usersOwnReturnIsStoredAndMarked() throws Exception {
		String token = newUserToken();

		createGoal(token, goalJson("House", 50000000, "2031-06-15", 0, 850)).andExpect(status().isCreated())
			.andExpect(jsonPath("$.assumedAnnualReturnBps").value(850))
			.andExpect(jsonPath("$.returnSetByUser").value(true));
	}

	@Test
	void targetDateTodayOrInThePastGives400() throws Exception {
		String token = newUserToken();

		for (String date : new String[] { TODAY, "2026-06-14" }) {
			createGoal(token, goalJson("Late", 100000, date, 0, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.detail").value("targetDate must be in the future"));
		}
	}

	@Test
	void invalidBodyGives400ListingEachBadField() throws Exception {
		String token = newUserToken();

		createGoal(token, """
				{"name":" ","targetPaise":0,"targetDate":"2027-01-01","savedPaise":-1,"assumedAnnualReturnBps":3001}
				""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[*].field",
					containsInAnyOrder("name", "targetPaise", "savedPaise", "assumedAnnualReturnBps")));
	}

	// ---- list and read ----

	@Test
	void listShowsOnlyMyGoalsThatAreNotArchivedNearestFirst() throws Exception {
		String token = newUserToken();
		String later = idOf(createGoal(token, goalJson("Car", 60000000, "2029-06-15", 0, null)));
		String sooner = idOf(createGoal(token, goalJson("Phone", 6000000, "2026-12-15", 0, null)));
		String archived = idOf(createGoal(token, goalJson("Old plan", 100000, "2027-06-15", 0, null)));
		archive(token, archived).andExpect(status().isNoContent());
		createGoal(newUserToken(), goalJson("Someone else's", 100000, "2027-06-15", 0, null));

		mockMvc.perform(get("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].id").value(sooner))
			.andExpect(jsonPath("$[1].id").value(later));
	}

	@Test
	void getReturnsTheGoal() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Bike", 12000000, "2027-06-15", 100000, null)));

		getGoal(token, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.savedPaise").value(100000));
	}

	// ---- update ----

	@Test
	void updateReplacesTheGoalAndIncrementsVersion() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Bike", 12000000, "2027-06-15", 0, null)));

		updateGoal(token, id, updateJson("Bigger bike", 15000000, "2028-06-15", 300000, 900, 0))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Bigger bike"))
			.andExpect(jsonPath("$.targetPaise").value(15000000))
			.andExpect(jsonPath("$.targetDate").value("2028-06-15"))
			.andExpect(jsonPath("$.savedPaise").value(300000))
			.andExpect(jsonPath("$.assumedAnnualReturnBps").value(900))
			.andExpect(jsonPath("$.returnSetByUser").value(true))
			.andExpect(jsonPath("$.version").value(1));

		// Leaving the return out goes back to the horizon default: 24 months -> 1 to 5 years -> 700 bps.
		updateGoal(token, id, updateJson("Bigger bike", 15000000, "2028-06-15", 300000, null, 1))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.assumedAnnualReturnBps").value(700))
			.andExpect(jsonPath("$.returnSetByUser").value(false))
			.andExpect(jsonPath("$.version").value(2));
	}

	@Test
	void updateWithStaleVersionGives409AndKeepsTheNewerGoal() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Bike", 12000000, "2027-06-15", 0, null)));
		updateGoal(token, id, updateJson("Bike", 12000000, "2027-06-15", 500000, null, 0))
			.andExpect(status().isOk()); // now version 1

		// A second tab still holding version 0 tries to save.
		updateGoal(token, id, updateJson("Scooter", 9000000, "2027-06-15", 0, null, 0))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

		getGoal(token, id).andExpect(jsonPath("$.name").value("Bike"))
			.andExpect(jsonPath("$.savedPaise").value(500000))
			.andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void updateToAPastTargetDateGives400() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Bike", 12000000, "2027-06-15", 0, null)));

		updateGoal(token, id, updateJson("Bike", 12000000, "2026-06-01", 0, null, 0))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// ---- archive ----

	@Test
	void archiveGives204KeepsTheRowAndHidesTheGoal() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Concert", 500000, "2026-09-15", 0, null)));

		archive(token, id).andExpect(status().isNoContent());

		getGoal(token, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		plan(token, id).andExpect(status().isNotFound());
		assertThat(jdbc.sql("SELECT status FROM goals WHERE id = ?").param(UUID.fromString(id)).query(String.class)
			.single()).isEqualTo("ARCHIVED");
		// Archiving again changes nothing and still answers 204.
		archive(token, id).andExpect(status().isNoContent());
	}

	// ---- another user's goal ----

	@Test
	void anotherUsersGoalGives404EverywhereAndStaysUnchanged() throws Exception {
		String ownerToken = newUserToken();
		String otherToken = newUserToken();
		String id = idOf(createGoal(ownerToken, goalJson("Wedding", 100000000, "2028-06-15", 0, null)));

		getGoal(otherToken, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		updateGoal(otherToken, id, updateJson("Hijacked", 100, "2028-06-15", 0, null, 0))
			.andExpect(status().isNotFound());
		archive(otherToken, id).andExpect(status().isNotFound());
		plan(otherToken, id).andExpect(status().isNotFound());

		getGoal(ownerToken, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Wedding"))
			.andExpect(jsonPath("$.status").value("ACTIVE"))
			.andExpect(jsonPath("$.version").value(0));
	}

	@Test
	void unknownGoalGives404() throws Exception {
		getGoal(newUserToken(), UUID.randomUUID().toString()).andExpect(status().isNotFound());
	}

	@Test
	void noTokenGives401() throws Exception {
		mockMvc.perform(get("/api/v1/goals"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	// ---- plan ----

	@Test
	void planWithOwnReturnAndInflation() throws Exception {
		String token = newUserToken();
		// Rs 1,00,000 in 24 months, Rs 20,000 saved, 12% a year, 6% inflation (calculator test row 11).
		String id = idOf(createGoal(token, goalJson("Car", 10000000, "2028-06-15", 2000000, 1200)));

		plan(token, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.goalId").value(id))
			.andExpect(jsonPath("$.months").value(24))
			.andExpect(jsonPath("$.monthlyPaise").value(322500))
			.andExpect(jsonPath("$.targetPaise").value(10000000))
			.andExpect(jsonPath("$.inflationAdjustedTargetPaise").value(11236000))
			.andExpect(jsonPath("$.savedPaise").value(2000000))
			.andExpect(jsonPath("$.onTrack").value(false))
			.andExpect(jsonPath("$.horizon.code").value("ONE_TO_FIVE_YEARS"))
			.andExpect(jsonPath("$.horizon.label").value("1 to 5 years"))
			.andExpect(jsonPath("$.horizon.productCategories", hasItem("Recurring deposit (RD)")))
			.andExpect(jsonPath("$.assumptions",
					hasItem("Assumed return 12.00% a year, compounded monthly (1.00% a month)")))
			.andExpect(jsonPath("$.assumptions", hasItem("Return set by you")))
			.andExpect(jsonPath("$.assumptions", hasItem("Inflation rate source: TEST VALUES - synthetic")))
			.andExpect(jsonPath("$.note").isNotEmpty());
	}

	@Test
	void planWithDefaultReturnNamesTheSource() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Phone", 6000000, "2027-03-15", 0, null)));

		plan(token, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.months").value(9))
			.andExpect(jsonPath("$.horizon.code").value("UNDER_ONE_YEAR"))
			.andExpect(jsonPath("$.inflationAdjustedTargetPaise").value(6000000))
			.andExpect(jsonPath("$.assumptions",
					hasItem("Default return for goals under 1 year away. Source: TEST VALUES - synthetic")))
			.andExpect(jsonPath("$.assumptions", not(hasItem("Return set by you"))));
	}

	@Test
	void planWhenSavingsAlreadyCoverTheTargetIsOnTrack() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Phone", 6000000, "2027-03-15", 6000000, null)));

		plan(token, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.monthlyPaise").value(0))
			.andExpect(jsonPath("$.onTrack").value(true));
	}

	@Test
	void planForAGoalWhoseDateHasPassedGives400() throws Exception {
		String token = newUserToken();
		String id = idOf(createGoal(token, goalJson("Old", 100000, "2027-03-15", 0, null)));
		// Simulate time passing: move the stored date into the past directly in the table.
		jdbc.sql("UPDATE goals SET target_date = ? WHERE id = ?")
			.params(LocalDate.parse("2026-06-01"), UUID.fromString(id))
			.update();

		plan(token, id).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// ---- helpers ----

	private String newUserToken() throws Exception {
		return DevTokens.userToken(mockMvc, "user-" + UUID.randomUUID());
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}

	private static String goalJson(String name, long targetPaise, String targetDate, long savedPaise,
			Integer returnBps) {
		return """
				{"name":"%s","targetPaise":%d,"targetDate":"%s","savedPaise":%d,"assumedAnnualReturnBps":%s}
				""".formatted(name, targetPaise, targetDate, savedPaise, returnBps);
	}

	private static String updateJson(String name, long targetPaise, String targetDate, long savedPaise,
			Integer returnBps, int version) {
		return """
				{"name":"%s","targetPaise":%d,"targetDate":"%s","savedPaise":%d,"assumedAnnualReturnBps":%s,"version":%d}
				""".formatted(name, targetPaise, targetDate, savedPaise, returnBps, version);
	}

	private ResultActions createGoal(String token, String json) throws Exception {
		return mockMvc.perform(post("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private ResultActions getGoal(String token, String id) throws Exception {
		return mockMvc.perform(get("/api/v1/goals/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token)));
	}

	private ResultActions updateGoal(String token, String id, String json) throws Exception {
		return mockMvc.perform(put("/api/v1/goals/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private ResultActions archive(String token, String id) throws Exception {
		return mockMvc.perform(delete("/api/v1/goals/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token)));
	}

	private ResultActions plan(String token, String id) throws Exception {
		return mockMvc.perform(get("/api/v1/goals/" + id + "/plan").header(HttpHeaders.AUTHORIZATION, bearer(token)));
	}

	private static String idOf(ResultActions result) throws Exception {
		String body = result.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

}
