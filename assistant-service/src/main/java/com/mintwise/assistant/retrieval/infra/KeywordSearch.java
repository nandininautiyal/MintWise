package com.mintwise.assistant.retrieval.infra;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.mintwise.assistant.retrieval.domain.KeywordMatching;
import com.mintwise.assistant.retrieval.domain.KeywordQuestion;
import com.mintwise.assistant.retrieval.domain.RetrievedChunk;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Search by words, with Postgres full-text search. Strong where vectors are weak: exact terms and section numbers. */
@Repository
public class KeywordSearch {

	/** ts_rank_cd is higher when more of the words are found, and closer together. The rest only breaks ties. */
	private static final String BEST_FIRST = """
			ORDER BY ts_rank_cd(c.tsv, websearch_to_tsquery('english', :words)) DESC, d.entry_key, c.ordinal
			""";

	private final JdbcClient jdbc;

	public KeywordSearch(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The best {@code limit} chunks by words. If the question names a section, all its chunks go in front:
	 * nothing says more clearly what the user is looking for.
	 */
	public List<RetrievedChunk> search(String question, KeywordMatching matching, String embeddingModel,
			int limit) {
		String words = (matching == KeywordMatching.ANY_WORD) ? KeywordQuestion.anyWord(question) : question;
		List<RetrievedChunk> found = new ArrayList<>(inNamedSections(question, words, embeddingModel));
		Set<UUID> alreadyFound = found.stream().map(RetrievedChunk::id).collect(Collectors.toSet());
		byWords(words, embeddingModel, limit).stream()
			.filter(chunk -> !alreadyFound.contains(chunk.id()))
			.forEach(found::add);
		return found;
	}

	private List<RetrievedChunk> byWords(String words, String embeddingModel, int limit) {
		return select("AND c.tsv @@ websearch_to_tsquery('english', :words)\n" + BEST_FIRST + "LIMIT :limit", words,
				embeddingModel)
			.param("limit", limit)
			.query((row, number) -> SearchableChunks.read(row))
			.list();
	}

	/** "Section 202" finds "Section 202(1)" but not "Section 20": the part before the bracket must be equal. */
	private List<RetrievedChunk> inNamedSections(String question, String words, String embeddingModel) {
		List<String> sections = KeywordQuestion.namedSections(question);
		if (sections.isEmpty()) {
			return List.of();
		}
		return select("AND split_part(c.section_ref, '(', 1) IN (:sections)\n" + BEST_FIRST, words, embeddingModel)
			.param("sections", sections)
			.query((row, number) -> SearchableChunks.read(row))
			.list();
	}

	private JdbcClient.StatementSpec select(String conditionAndOrder, String words, String embeddingModel) {
		return jdbc
			.sql("SELECT " + SearchableChunks.COLUMNS + "\n" + SearchableChunks.FROM_AND_FILTERS + conditionAndOrder)
			.param("words", words)
			.param("law", SearchableChunks.LAW)
			.param("taxYear", SearchableChunks.TAX_YEAR)
			.param("embeddingModel", embeddingModel);
	}

}
