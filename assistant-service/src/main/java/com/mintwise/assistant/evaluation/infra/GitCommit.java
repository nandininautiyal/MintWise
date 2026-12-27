package com.mintwise.assistant.evaluation.infra;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

/** Asks git which code is running, so that a saved evaluation can be traced back to it. */
@Component
public class GitCommit {

	/**
	 * The current commit, with "-dirty" behind it if there are uncommitted changes: then the commit alone
	 * doesn't say what was measured. "unknown" if git isn't there or this isn't a repository.
	 */
	public String current() {
		try {
			String commit = git("rev-parse", "HEAD");
			return git("status", "--porcelain").isEmpty() ? commit : commit + "-dirty";
		}
		catch (IOException ex) {
			return "unknown";
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return "unknown";
		}
	}

	/** Only the fixed commands above, never anything from a request. */
	private static String git(String command, String option) throws IOException, InterruptedException {
		Process process = new ProcessBuilder("git", command, option).redirectError(ProcessBuilder.Redirect.DISCARD)
			.start();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
		if (process.waitFor() != 0) {
			throw new IOException("git " + command + " failed");
		}
		return output;
	}

}
