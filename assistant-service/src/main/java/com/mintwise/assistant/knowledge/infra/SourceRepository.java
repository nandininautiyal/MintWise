package com.mintwise.assistant.knowledge.infra;

import com.mintwise.assistant.knowledge.domain.Source;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The {@code sources} table: a copy of the file list in sources.yaml, updated at every ingest. */
@Repository
public class SourceRepository {

	private final JdbcClient jdbc;

	public SourceRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void save(Source source) {
		jdbc.sql("""
				INSERT INTO sources (id, publisher, title, base_url, licence_note, reuse_allowed)
				VALUES (:id, :publisher, :title, :baseUrl, :licenceNote, :reuseAllowed)
				ON CONFLICT (id) DO UPDATE SET publisher = EXCLUDED.publisher, title = EXCLUDED.title,
				  base_url = EXCLUDED.base_url, licence_note = EXCLUDED.licence_note,
				  reuse_allowed = EXCLUDED.reuse_allowed
				""")
			.param("id", source.id())
			.param("publisher", source.publisher())
			.param("title", source.title())
			.param("baseUrl", source.baseUrl())
			.param("licenceNote", source.licenceNote())
			.param("reuseAllowed", source.reuseAllowed())
			.update();
	}

}
