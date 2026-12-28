package com.mintwise.assistant.evaluation.domain;

import java.time.Duration;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import com.mintwise.assistant.evaluation.domain.QuestionResult.Placement;
import com.mintwise.assistant.evaluation.infra.EvalRunRepository;
import com.mintwise.assistant.evaluation.infra.GitCommit;
import com.mintwise.assistant.knowledge.domain.Chunker;
import com.mintwise.assistant.retrieval.domain.HybridRetriever;
import com.mintwise.assistant.retrieval.domain.KeywordMatching;
import com.mintwise.assistant.retrieval.domain.PromptBudget;
import com.mintwise.assistant.retrieval.domain.ReciprocalRankFusion;
import com.mintwise.assistant.retrieval.domain.RelevanceGate;
import com.mintwise.assistant.retrieval.domain.Retrieval;
import com.mintwise.assistant.retrieval.domain.RetrievedChunk;
import com.mintwise.assistant.retrieval.domain.SearchedCorpus;
import com.mintwise.llm.LlmClient;
import org.springframework.stereotype.Service;

/**
 * Runs every golden question through search, without the language model, and measures the result
 * (docs/lld-assistant.md, Section 10). It searches with the same HybridRetriever as the app, so it measures
 * what users will get.
 */
@Service
public class RetrievalEvaluation {

	private final HybridRetriever retriever;

	private final LlmClient llm;

	private final Chunker chunker;

	private final EvalRunRepository runs;

	private final GitCommit gitCommit;

	public RetrievalEvaluation(HybridRetriever retriever, LlmClient llm, Chunker chunker, EvalRunRepository runs,
			GitCommit gitCommit) {
		this.retriever = retriever;
		this.llm = llm;
		this.chunker = chunker;
		this.runs = runs;
		this.gitCommit = gitCommit;
	}

	/**
	 * Measures, saves the run in eval_runs and returns the report as Markdown. Synchronized: two runs at the
	 * same time would slow each other down and spoil the times.
	 */
	public synchronized String run(List<GoldenEntry> golden) {
		List<GoldenEntry> entries = golden.stream().filter(GoldenEntry::isFinished).toList();
		// Not measured: the first call may have to load the embedding model.
		retriever.retrieve("warm-up question about income tax");
		List<QuestionResult> results = entries.stream().map(this::evaluate).toList();

		UUID runId = UUID.randomUUID();
		String commit = gitCommit.current();
		Map<String, Object> config = config();
		RetrievalReport report = new RetrievalReport(results, retriever.gate());
		runs.save(runId, commit, config, report.metrics(), results);
		return report.toMarkdown(runId, commit, config);
	}

	private QuestionResult evaluate(GoldenEntry entry) {
		Retrieval retrieval = retriever.retrieve(entry.question());
		Map<SearchMode, Placement> placements = new EnumMap<>(SearchMode.class);
		if (entry.kind() == Kind.ANSWERABLE) {
			List<RetrievedChunk> vector = retrieval.vectorChunks();
			List<RetrievedChunk> allWords = retriever.searchKeywords(entry.question(), KeywordMatching.ALL_WORDS);
			placements.put(SearchMode.VECTOR, place(entry, vector));
			placements.put(SearchMode.KEYWORD_ANY_WORD, place(entry, retrieval.keyword()));
			placements.put(SearchMode.KEYWORD_ALL_WORDS, place(entry, allWords));
			placements.put(SearchMode.HYBRID_ANY_WORD, place(entry, retrieval.fused()));
			placements.put(SearchMode.HYBRID_ALL_WORDS, place(entry, ReciprocalRankFusion.fuse(vector, allWords)));
		}
		List<String> found = retrieval.fused().stream().map(c -> c.entryKey() + ": " + c.sectionRef()).toList();
		return new QuestionResult(entry.id(), entry.kind(), entry.verified(), placements, retrieval.topSimilarity(),
				retrieval.inTopOfBoth(), millis(retrieval.embedTime()), millis(retrieval.searchTime()), found);
	}

	private static Placement place(GoldenEntry entry, List<RetrievedChunk> ranked) {
		List<RetrievedChunk> top = ranked.stream().limit(RetrievalMetrics.DEPTH).toList();
		Integer rank = null;
		for (int i = 0; i < top.size() && rank == null; i++) {
			if (isRight(entry, top.get(i))) {
				rank = i + 1;
			}
		}
		List<RetrievedChunk> prompt = PromptBudget.pack(top);
		List<RetrievedChunk> rightInPrompt = prompt.stream().filter(chunk -> isRight(entry, chunk)).toList();
		boolean allFacts = entry.keyFacts()
			.stream()
			.allMatch(fact -> rightInPrompt.stream().anyMatch(chunk -> fact.isIn(chunk.body())));
		return new Placement(rank, !rightInPrompt.isEmpty(), allFacts, prompt.size());
	}

	private static boolean isRight(GoldenEntry entry, RetrievedChunk chunk) {
		return entry.isAnsweredBy(chunk.entryKey(), chunk.sectionRef(), chunk.body());
	}

	/** Everything that can change the numbers, so that two saved runs can be compared. */
	private Map<String, Object> config() {
		Map<String, Object> config = new LinkedHashMap<>();
		config.put("mode", "retrieval-only");
		config.put("embeddingModel", llm.modelNames().embeddingModel());
		// The setting, and what is really in the database: they differ if nobody ingested after a change.
		config.put("chunkMinTokens", chunker.minTokens());
		config.put("chunkMaxTokens", chunker.maxTokens());
		SearchedCorpus corpus = retriever.searchedCorpus();
		config.put("searchedChunks", corpus.chunks());
		config.put("searchedChunksMedianTokens", corpus.medianTokens());
		config.put("searchedChunksMaxTokens", corpus.maxTokens());
		config.put("resultsPerSearch", HybridRetriever.RESULTS_PER_SEARCH);
		config.put("keywordMatching", KeywordMatching.ANY_WORD);
		config.put("rrfK", ReciprocalRankFusion.K);
		config.put("rrfKeep", ReciprocalRankFusion.KEEP);
		config.put("gateThreshold", retriever.gate().threshold());
		config.put("gateTopOfBoth", RelevanceGate.TOP);
		config.put("promptMaxTokens", PromptBudget.MAX_TOKENS);
		config.put("promptMaxChunks", PromptBudget.MAX_CHUNKS);
		return config;
	}

	private static double millis(Duration duration) {
		return duration.toNanos() / 1_000_000.0;
	}

}
