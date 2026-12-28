package com.mintwise.assistant.knowledge.domain;

import java.util.List;
import java.util.Optional;

import com.mintwise.assistant.knowledge.infra.CorpusReader;
import org.springframework.stereotype.Service;

/** Reads the corpus from the downloaded files. Storing it is {@link IngestService}'s job. */
@Service
public class CorpusService {

	private final CorpusReader reader;

	private final Chunker chunker;

	public CorpusService(CorpusReader reader, Chunker chunker) {
		this.reader = reader;
		this.chunker = chunker;
	}

	/** Every chunk of every source we may reuse. */
	public List<Chunk> chunks() {
		return reader.readAll().stream().flatMap(document -> chunker.chunk(document.text()).stream()).toList();
	}

	/** The documents of every source we may reuse. */
	public List<SourceDocument> documents() {
		return reader.readAll();
	}

	public Optional<Source> source(String sourceId) {
		return reader.source(sourceId);
	}

	/** The documents of one source, in the order of sources.yaml. */
	public List<SourceDocument> documents(String sourceId) {
		return reader.read(sourceId);
	}

}
