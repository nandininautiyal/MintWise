package com.mintwise.assistant.retrieval.infra;

import com.mintwise.assistant.retrieval.domain.SearchedCorpus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Counts the chunks that pass the same filters as the searches. */
@Repository
public class SearchedCorpusQuery {

	private final JdbcClient jdbc;

	public SearchedCorpusQuery(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public SearchedCorpus measure(String embeddingModel) {
		return jdbc
			.sql("""
					SELECT count(*) AS chunks,
					       coalesce(percentile_disc(0.5) WITHIN GROUP (ORDER BY c.token_count), 0) AS median_tokens,
					       coalesce(max(c.token_count), 0) AS max_tokens
					""" + SearchableChunks.FROM_AND_FILTERS)
			.param("law", SearchableChunks.LAW)
			.param("taxYear", SearchableChunks.TAX_YEAR)
			.param("embeddingModel", embeddingModel)
			.query((row, number) -> new SearchedCorpus(row.getInt("chunks"), row.getInt("median_tokens"),
					row.getInt("max_tokens")))
			.single();
	}

}
