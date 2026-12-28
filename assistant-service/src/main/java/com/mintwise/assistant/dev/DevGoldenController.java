package com.mintwise.assistant.dev;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.mintwise.assistant.evaluation.domain.GoldenEntry;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Place;
import com.mintwise.assistant.evaluation.domain.KeyFact;
import com.mintwise.assistant.evaluation.infra.GoldenSetReader;
import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.domain.Chunker;
import com.mintwise.assistant.knowledge.domain.CorpusService;
import com.mintwise.assistant.knowledge.domain.SourceDocument;
import com.mintwise.common.error.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dev-only: shows each question of the golden set next to the text that should answer it, so a person can
 * check it (task A5). Reads the golden set and the corpus files again on every call, so an edited
 * golden.yaml shows without a restart. No database and no model.
 */
@RestController
@Profile("dev")
public class DevGoldenController {

	private static final MediaType PLAIN_TEXT = new MediaType("text", "plain", StandardCharsets.UTF_8);

	private final CorpusService corpusService;

	private final Path goldenSet;

	private final Chunker chunker;

	public DevGoldenController(CorpusService corpusService, Chunker chunker,
			@Value("${mintwise.evaluation.golden-set}") String goldenSet) {
		this.corpusService = corpusService;
		this.chunker = chunker;
		this.goldenSet = Path.of(goldenSet);
	}

	/**
	 * @param id only this entry
	 * @param all true: also the entries that are already verified
	 */
	@GetMapping("/dev/golden")
	public ResponseEntity<String> golden(@RequestParam(required = false) String id,
			@RequestParam(defaultValue = "false") boolean all) {
		List<GoldenEntry> entries = GoldenSetReader.read(goldenSet);
		List<GoldenEntry> shown = entries.stream()
			.filter(entry -> (id != null) ? entry.id().equals(id) : all || !entry.verified())
			.filter(entry -> id != null || !entry.question().isBlank())
			.toList();
		if (id != null && shown.isEmpty()) {
			throw new NotFoundException("The golden set has no entry with this id");
		}
		Map<String, SourceDocument> documents = corpusService.documents()
			.stream()
			.collect(Collectors.toMap(SourceDocument::entryKey, Function.identity()));

		StringBuilder page = new StringBuilder();
		page.append("%d of %d entries verified, %d without a question. Showing %d.\n".formatted(
				entries.stream().filter(GoldenEntry::verified).count(), entries.size(),
				entries.stream().filter(entry -> entry.question().isBlank()).count(), shown.size()));
		shown.forEach(entry -> append(page, entry, documents));
		return ResponseEntity.ok().contentType(PLAIN_TEXT).body(page.toString());
	}

	private void append(StringBuilder page, GoldenEntry entry, Map<String, SourceDocument> documents) {
		page.append("\n").append("=".repeat(100)).append("\n");
		page.append("%s   [%s]\n".formatted(entry.id(), entry.verified() ? "verified" : "NOT VERIFIED"));
		page.append("Question:  ").append(entry.question()).append("\n");
		if (!entry.isFinished()) {
			page.append("Not finished: no kind or expected answer yet\n");
			return;
		}
		page.append("Kind:      ").append(entry.kind()).append("\n");
		if (entry.kind() == Kind.OUT_OF_SCOPE) {
			page.append("Route:     ").append(entry.expectedRoute()).append("\n");
		}
		if (entry.kind() == Kind.UNANSWERABLE) {
			page.append("Why:       ").append(entry.why()).append("\n");
		}
		if (entry.kind() == Kind.ANSWERABLE) {
			page.append("Key facts: ")
				.append(entry.keyFacts().stream().map(KeyFact::toString).collect(Collectors.joining("  |  ")))
				.append("\n");
			if (entry.mustMentionRegime() != null) {
				page.append("Regime:    the answer must mention the ").append(entry.mustMentionRegime()).append(" regime\n");
			}
			entry.expected().forEach(place -> append(page, entry, place, documents.get(place.entry())));
		}
	}

	/** The parts of a split unit without a key fact are only named: search must find the ones shown in full. */
	private void append(StringBuilder page, GoldenEntry entry, Place place, SourceDocument document) {
		if (document == null) {
			page.append("\n!! sources.yaml has no entry ").append(place.entry()).append("\n");
			return;
		}
		List<Chunk> chunks = chunker.chunk(document.text())
			.stream()
			.filter(chunk -> place.covers(document.entryKey(), chunk.sectionRef()))
			.toList();
		page.append("\nExpected:  %s%s\nSource:    %s\n".formatted(place.entry(),
				(place.unit() != null) ? ", unit " + place.unit() : "", document.url()));
		if (chunks.isEmpty()) {
			page.append("!! No chunk covers this unit\n");
		}
		for (Chunk chunk : chunks) {
			if (entry.isAnsweredBy(document.entryKey(), chunk.sectionRef(), chunk.body())) {
				page.append("--- ").append(chunk.headingPath()).append("\n").append(chunk.body()).append("\n");
			}
			else {
				page.append("--- (another part of ").append(chunk.sectionRef()).append(", without a key fact)\n");
			}
		}
	}

}
