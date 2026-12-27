package com.mintwise.assistant.dev;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import com.mintwise.assistant.evaluation.domain.RetrievalEvaluation;
import com.mintwise.assistant.evaluation.infra.GoldenSetReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dev-only: measures search with the golden set (task A6). An endpoint and not a separate program, because
 * the running app already has the database, the model connection and the login. The caller waits for the
 * report. POST, because every call saves a run in eval_runs.
 */
@RestController
@Profile("dev")
public class DevEvaluationController {

	private static final MediaType MARKDOWN = new MediaType("text", "markdown", StandardCharsets.UTF_8);

	private final RetrievalEvaluation evaluation;

	private final Path goldenSet;

	public DevEvaluationController(RetrievalEvaluation evaluation,
			@Value("${mintwise.evaluation.golden-set}") String goldenSet) {
		this.evaluation = evaluation;
		this.goldenSet = Path.of(goldenSet);
	}

	@PostMapping("/dev/eval/retrieval")
	public ResponseEntity<String> retrieval() {
		return ResponseEntity.ok().contentType(MARKDOWN).body(evaluation.run(GoldenSetReader.read(goldenSet)));
	}

}
