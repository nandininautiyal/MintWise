package com.mintwise.assistant.retrieval.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import com.mintwise.assistant.retrieval.domain.RetrievedChunk;

/**
 * What both searches share: the columns they read and, above all, which chunks they may return. In one
 * place, so that the two can't drift apart.
 */
public final class SearchableChunks {

	/** v1 answers only for this law and year. The chunk's own values count, not its document's. */
	public static final String LAW = "ITA_2025";

	public static final String TAX_YEAR = "2026-27";

	static final String COLUMNS = "c.id, d.entry_key, c.section_ref, c.heading_path, c.body, d.url, c.token_count";

	/** Needs the parameters law, taxYear and embeddingModel. */
	static final String FROM_AND_FILTERS = """
			FROM chunks c
			JOIN documents d ON d.id = c.document_id
			JOIN sources s ON s.id = d.source_id
			WHERE d.status = 'ACTIVE'
			  AND s.reuse_allowed
			  AND c.law = :law
			  AND c.tax_year = :taxYear
			  AND c.embedding_model = :embeddingModel
			""";

	private SearchableChunks() {
		// constants and one helper only
	}

	static RetrievedChunk read(ResultSet row) throws SQLException {
		return new RetrievedChunk(row.getObject("id", UUID.class), row.getString("entry_key"),
				row.getString("section_ref"), row.getString("heading_path"), row.getString("body"), row.getString("url"),
				row.getInt("token_count"));
	}

}
