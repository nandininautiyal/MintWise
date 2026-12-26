package com.mintwise.assistant;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Task A3: the dev endpoints /dev/corpus/*, on the made-up rule of application-test.properties. */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class DevCorpusIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@Test
	void summaryCountsDocumentsAndChunks() throws Exception {
		mockMvc.perform(get("/dev/corpus/summary").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.documents").value(1))
			.andExpect(jsonPath("$.chunks").value(2))
			.andExpect(jsonPath("$.chunksPerDocument.RULE-1").value(2))
			.andExpect(jsonPath("$.aboveMaximum").value(0))
			.andExpect(jsonPath("$.rateTableChunks", hasSize(0)));
	}

	/** Unit (2) has a law override, so it stays a chunk of its own although both units are tiny. */
	@Test
	void sampleReturnsChunksWithHeadingPathLawAndSeed() throws Exception {
		mockMvc.perform(get("/dev/corpus/sample?size=5&seed=42").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.seed").value(42))
			.andExpect(jsonPath("$.chunks", hasSize(2)))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 0)].sectionRef").value("Rule 1(1)"))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 0)].headingPath").value("Test rules > Rule 1: Made-up limits > (1)"))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 0)].lawTag.law").value("ITA_2025"))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 0)].body",
					hasItem(containsString("Sl. No.: 1 | Location: Big city. | Percentage: 50%"))))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 1)].sectionRef").value("Rule 1(2)"))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 1)].lawTag.law").value("ITA_1961"))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 1)].lawTag.taxYear").value("2025-26"))
			.andExpect(jsonPath("$.chunks[?(@.ordinal == 1)].body", hasItem(containsString("means ½ a made-up place."))))
			.andExpect(content().string(not(containsString("must not be read"))))
			.andExpect(content().string(not(containsString("contradicts the law"))));
	}

	@Test
	void sizeAboveTheLimitIs400() throws Exception {
		mockMvc.perform(get("/dev/corpus/sample?size=51").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(status().isBadRequest());
	}

	@Test
	void bothNeedAToken() throws Exception {
		mockMvc.perform(get("/dev/corpus/summary")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/dev/corpus/sample")).andExpect(status().isUnauthorized());
	}

	private String bearer() {
		return "Bearer " + DevTokens.sign(devSecret, "dev-user-1");
	}

}
