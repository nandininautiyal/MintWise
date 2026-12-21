package com.mintwise.llm.ollama;

/**
 * Puts Qwen3-Embedding's task instruction in front of a search question. Pure Java, no Spring.
 * <p>
 * The format is the model's own, from its model card (huggingface.co/Qwen/Qwen3-Embedding-0.6B,
 * function {@code get_detailed_instruct}) and its config_sentence_transformers.json:
 * <pre>
 * f'Instruct: {task_description}\nQuery:{query}'
 * </pre>
 * A newline before "Query:" and <b>no space</b> after it. Only queries get it; the model card says
 * "No need to add instruction for retrieval documents", so documents are embedded as they are.
 * Leaving it out costs about 1% to 5% retrieval quality (same model card).
 * <p>
 * This belongs to the Qwen model, not to retrieval in general: another embedding model needs its
 * own prefix (or none), which is why it lives in the Ollama implementation, not in callers.
 */
public final class QueryInstruction {

	private QueryInstruction() {
		// static helper only
	}

	/**
	 * @param task one English sentence describing the search task (the model card recommends English
	 *        instructions even for other languages, because the model was trained mostly on them)
	 * @param query the user's question, unchanged
	 */
	public static String format(String task, String query) {
		if (task == null || task.isBlank()) {
			throw new IllegalArgumentException("task must not be blank");
		}
		if (query == null) {
			throw new IllegalArgumentException("query must not be null");
		}
		return "Instruct: " + task + "\nQuery:" + query;
	}

}
