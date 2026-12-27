package com.mintwise.assistant.retrieval.infra;

import java.util.Arrays;
import java.util.List;

import com.mintwise.assistant.retrieval.domain.VectorHit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Search by meaning: the chunks whose vectors point in the same direction as the question's. */
@Repository
public class VectorSearch {

	private final JdbcClient jdbc;

	public VectorSearch(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * {@code <=>} is pgvector's cosine distance, so 1 minus it is the similarity.
	 * <p>
	 * The HNSW index finds the nearest vectors first and applies the filters afterwards, so it could end
	 * with fewer than the limit. The iterative scan makes it go on until it has enough. SET LOCAL lasts until the
	 * end of the transaction, which is why this method needs one.
	 */
	@Transactional(readOnly = true)
	public List<VectorHit> search(float[] question, String embeddingModel, int limit) {
		jdbc.sql("SET LOCAL hnsw.iterative_scan = strict_order").update();
		return jdbc
			.sql("SELECT " + SearchableChunks.COLUMNS + ", 1 - (c.embedding <=> CAST(:question AS vector)) AS similarity\n"
					+ SearchableChunks.FROM_AND_FILTERS + """
							ORDER BY c.embedding <=> CAST(:question AS vector)
							LIMIT :limit
							""")
			.param("question", Arrays.toString(question))
			.param("law", SearchableChunks.LAW)
			.param("taxYear", SearchableChunks.TAX_YEAR)
			.param("embeddingModel", embeddingModel)
			.param("limit", limit)
			.query((row, number) -> new VectorHit(SearchableChunks.read(row), row.getDouble("similarity")))
			.list();
	}

}
