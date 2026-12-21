package com.mintwise.llm;

import java.util.Objects;

/**
 * What one chat call sends to the model: the system prompt (rules for the model) and one user
 * message (the question, with any sources). The assistant sends no chat history to the model
 * (docs/lld-assistant.md, Section 9), so this is all a call needs.
 */
public record ChatPrompt(String system, String user) {

	public ChatPrompt {
		Objects.requireNonNull(system, "system");
		Objects.requireNonNull(user, "user");
	}

}
