package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** POST /dev/seed-transactions in the dev profile. (Its absence elsewhere: DevTokenAbsentTest.) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class DevSeedIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void seedsTheCallerOnceAndTheListShowsIt() throws Exception {
		String token = DevTokens.userToken(mockMvc, "user-" + UUID.randomUUID());

		String seeded = mockMvc.perform(post("/dev/seed-transactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		int inserted = JsonPath.read(seeded, "$.inserted");
		assertThat(inserted).isGreaterThan(100);

		mockMvc.perform(get("/api/v1/transactions?category=SALARY").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].direction").value("CREDIT"));

		// A second seed would double every total, so it is refused.
		mockMvc.perform(post("/dev/seed-transactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_SEEDED"));
	}

	@Test
	void seedNeedsAToken() throws Exception {
		mockMvc.perform(post("/dev/seed-transactions")).andExpect(status().isUnauthorized());
	}

}
