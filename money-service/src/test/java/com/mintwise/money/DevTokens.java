package com.mintwise.money;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Gets real tokens for tests the same way a developer does: by calling {@code POST /dev/token}.
 * Only works in tests that run with the "dev" profile.
 */
final class DevTokens {

	private DevTokens() {
	}

	/** A user token: no scopes. */
	static String userToken(MockMvc mockMvc, String subject) throws Exception {
		return request(mockMvc, "{\"subject\":\"" + subject + "\"}");
	}

	/** A service-to-service token with the "internal" scope. */
	static String internalToken(MockMvc mockMvc, String subject) throws Exception {
		return request(mockMvc, "{\"subject\":\"" + subject + "\",\"scopes\":[\"internal\"]}");
	}

	private static String request(MockMvc mockMvc, String json) throws Exception {
		String body = mockMvc.perform(post("/dev/token").contentType(MediaType.APPLICATION_JSON).content(json))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(body, "$.accessToken");
	}

}
