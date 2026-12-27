package com.mintwise.assistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import com.mintwise.assistant.evaluation.domain.GoldenEntry;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Place;
import com.mintwise.assistant.evaluation.domain.KeyFact;
import com.mintwise.assistant.evaluation.infra.GoldenSetReader;
import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.infra.CorpusProperties;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.RealCorpus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Checks eval/golden.yaml itself. It can show that an entry fits the corpus, not that the answer is right:
 * a person does that, and then sets verified to true. Each test collects every problem before it fails, so
 * one run shows them all.
 */
class GoldenSetTest {

	/** Tests run in the module folder; the file is in the repository root. */
	private static final Path FILE = Path.of("../eval/golden.yaml");

	/** So many of the source's words in a row count as copied. */
	private static final int COPIED_WORDS = 5;

	/** Entries whose answer is put together from several places, each with only some of the key facts. */
	private static final Set<String> COMBINES_PLACES = Set.of("nandini-02");

	private static List<GoldenEntry> all;

	/** Without the entries that have no kind yet. */
	private static List<GoldenEntry> finished;

	@BeforeAll
	static void read() {
		all = GoldenSetReader.read(FILE);
		finished = all.stream().filter(GoldenEntry::isFinished).toList();
		System.out.printf("Golden set: %d of %d entries verified, %d not finished%n",
				all.stream().filter(GoldenEntry::verified).count(), all.size(), all.size() - finished.size());
	}

	@Test
	void idsAreUnique() {
		assertThat(all).extracting(GoldenEntry::id).doesNotContainNull().doesNotHaveDuplicates();
	}

	@Test
	void everyKindHasItsOwnFieldsAndNoOthers() {
		List<String> problems = new ArrayList<>();
		for (GoldenEntry entry : finished) {
			boolean answerable = entry.kind() == Kind.ANSWERABLE;
			check(problems, entry, !entry.question().isBlank(), "has no question");
			check(problems, entry, answerable != entry.expected().isEmpty(), "expected: only and always for ANSWERABLE");
			check(problems, entry, answerable ? entry.keyFacts().size() >= 1 && entry.keyFacts().size() <= 3
					: entry.keyFacts().isEmpty(), "key-facts: 1 to 3 for ANSWERABLE, otherwise none");
			check(problems, entry, answerable || entry.mustMentionRegime() == null,
					"must-mention-regime: only for ANSWERABLE");
			check(problems, entry, (entry.kind() == Kind.OUT_OF_SCOPE) == (entry.expectedRoute() != null),
					"expected-route: only and always for OUT_OF_SCOPE");
			check(problems, entry, (entry.kind() == Kind.UNANSWERABLE) == (entry.why() != null),
					"why: only and always for UNANSWERABLE");
		}
		assertThat(problems).isEmpty();
	}

	@Test
	void anUnfinishedEntryIsNotVerified() {
		assertThat(all).filteredOn(entry -> !entry.isFinished()).noneMatch(GoldenEntry::verified);
	}

	@Test
	void everyExpectedPlaceIsInSourcesYamlAndNotLeftOut() throws IOException {
		CorpusProperties corpus = RealCorpus.properties();
		List<String> problems = new ArrayList<>();
		for (GoldenEntry entry : finished) {
			for (Place place : entry.expected()) {
				List<Entry> found = corpus.entries().stream().filter(e -> e.id().equals(place.entry())).toList();
				check(problems, entry, found.size() == 1, "no entry " + place.entry() + " in sources.yaml");
				check(problems, entry, found.stream().allMatch(
						e -> place.unit() == null || e.keep().isEmpty() || e.keep().contains(place.unit())),
						place + " is not in the entry's keep list");
				check(problems, entry, corpus.exclusions().stream().noneMatch(
						e -> e.entry().equals(place.entry()) && e.unit().equals(place.unit())), place + " is excluded");
			}
		}
		assertThat(problems).isEmpty();
	}

	/** One chunk of the place must have them all, because that chunk is what the model will answer from. */
	@Test
	@EnabledIf("com.mintwise.assistant.knowledge.infra.RealCorpus#isDownloaded")
	void everyKeyFactIsInTheTextOfEveryExpectedPlace() throws IOException {
		List<Chunk> chunks = RealCorpus.chunks();
		List<String> problems = new ArrayList<>();
		for (GoldenEntry entry : finished) {
			if (COMBINES_PLACES.contains(entry.id())) {
				continue;
			}
			for (Place place : entry.expected()) {
				check(problems, entry, chunksOf(place, chunks)
					.anyMatch(chunk -> entry.keyFacts().stream().allMatch(fact -> fact.isIn(chunk.body()))),
						"no chunk of " + place + " has all of " + entry.keyFacts());
			}
		}
		assertThat(problems).isEmpty();
	}

	/** Every place must add a fact, and every fact must be in one of the places. */
	@Test
	@EnabledIf("com.mintwise.assistant.knowledge.infra.RealCorpus#isDownloaded")
	void anEntryThatCombinesPlacesFindsAllItsKeyFactsInThem() throws IOException {
		List<Chunk> chunks = RealCorpus.chunks();
		List<GoldenEntry> combined = finished.stream().filter(e -> COMBINES_PLACES.contains(e.id())).toList();
		assertThat(combined).hasSameSizeAs(COMBINES_PLACES);
		List<String> problems = new ArrayList<>();
		for (GoldenEntry entry : combined) {
			for (Place place : entry.expected()) {
				check(problems, entry, chunksOf(place, chunks)
					.anyMatch(chunk -> entry.keyFacts().stream().anyMatch(fact -> fact.isIn(chunk.body()))),
						place + " has none of the key facts");
			}
			for (KeyFact fact : entry.keyFacts()) {
				check(problems, entry, entry.expected().stream().flatMap(place -> chunksOf(place, chunks))
					.anyMatch(chunk -> fact.isIn(chunk.body())), "no expected place has " + fact);
			}
		}
		assertThat(problems).isEmpty();
	}

	@Test
	@EnabledIf("com.mintwise.assistant.knowledge.infra.RealCorpus#isDownloaded")
	void noQuestionCopiesTheWordingOfItsSource() throws IOException {
		List<Chunk> chunks = RealCorpus.chunks();
		List<String> problems = new ArrayList<>();
		for (GoldenEntry entry : finished) {
			String[] words = words(entry.question()).split(" ");
			for (int i = 0; i + COPIED_WORDS <= words.length; i++) {
				String run = " " + String.join(" ", Arrays.copyOfRange(words, i, i + COPIED_WORDS)) + " ";
				check(problems, entry, entry.expected().stream().flatMap(place -> chunksOf(place, chunks))
					.noneMatch(chunk -> (" " + words(chunk.textToEmbed()) + " ").contains(run)), "copies \"" + run.strip() + "\"");
			}
		}
		assertThat(problems).isEmpty();
	}

	private static Stream<Chunk> chunksOf(Place place, List<Chunk> chunks) {
		return chunks.stream().filter(chunk -> place.covers(chunk.documentId(), chunk.sectionRef()));
	}

	/** Only letters and digits, in lower case, with one space between words. */
	private static String words(String text) {
		return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
	}

	private static void check(List<String> problems, GoldenEntry entry, boolean ok, String problem) {
		if (!ok) {
			problems.add(entry.id() + ": " + problem);
		}
	}

}
