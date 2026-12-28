package com.mintwise.assistant.retrieval.domain;

import java.time.Duration;
import java.util.List;

import com.mintwise.assistant.retrieval.infra.KeywordSearch;
import com.mintwise.assistant.retrieval.infra.SearchedCorpusQuery;
import com.mintwise.assistant.retrieval.infra.VectorSearch;
import com.mintwise.llm.LlmClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Finds the chunks that may answer a question: by meaning (vectors) and by words, merged into one list
 * (docs/lld-assistant.md, Section 6, steps 3 to 7).
 * <p>
 * The two searches run one after the other. They take milliseconds; nearly all the time goes into
 * embedding the question, which has to finish first anyway.
 */
@Service
public class HybridRetriever {

	/** How many chunks each of the two searches may add to the fusion. */
	public static final int RESULTS_PER_SEARCH = 20;

	private final LlmClient llm;

	private final VectorSearch vectorSearch;

	private final KeywordSearch keywordSearch;

	private final SearchedCorpusQuery searchedCorpus;

	private final RelevanceGate gate;

	public HybridRetriever(LlmClient llm, VectorSearch vectorSearch, KeywordSearch keywordSearch,
			SearchedCorpusQuery searchedCorpus, @Value("${mintwise.retrieval.gate-threshold}") double gateThreshold) {
		this.llm = llm;
		this.vectorSearch = vectorSearch;
		this.keywordSearch = keywordSearch;
		this.searchedCorpus = searchedCorpus;
		this.gate = new RelevanceGate(gateThreshold);
	}

	public Retrieval retrieve(String question) {
		long start = System.nanoTime();
		float[] questionVector = llm.embedQuery(question);
		long embedded = System.nanoTime();

		String embeddingModel = llm.modelNames().embeddingModel();
		List<VectorHit> vector = vectorSearch.search(questionVector, embeddingModel, RESULTS_PER_SEARCH);
		List<RetrievedChunk> keyword = keywordSearch.search(question, KeywordMatching.ANY_WORD, embeddingModel,
				RESULTS_PER_SEARCH);
		List<RetrievedChunk> vectorChunks = vector.stream().map(VectorHit::chunk).toList();
		List<RetrievedChunk> fused = ReciprocalRankFusion.fuse(vectorChunks, keyword);
		long searched = System.nanoTime();

		double topSimilarity = vector.isEmpty() ? 0 : vector.getFirst().similarity();
		boolean inTopOfBoth = RelevanceGate.inTopOfBoth(vectorChunks, keyword);
		return new Retrieval(vector, keyword, fused, inTopOfBoth, gate.passes(topSimilarity, inTopOfBoth),
				Duration.ofNanos(embedded - start), Duration.ofNanos(searched - embedded));
	}

	/** Only the keyword search, so that the evaluation can compare the two ways of matching. */
	public List<RetrievedChunk> searchKeywords(String question, KeywordMatching matching) {
		return keywordSearch.search(question, matching, llm.modelNames().embeddingModel(), RESULTS_PER_SEARCH);
	}

	/** What the searches choose from, so that a saved evaluation says which chunks it was run on. */
	public SearchedCorpus searchedCorpus() {
		return searchedCorpus.measure(llm.modelNames().embeddingModel());
	}

	public RelevanceGate gate() {
		return gate;
	}

}
