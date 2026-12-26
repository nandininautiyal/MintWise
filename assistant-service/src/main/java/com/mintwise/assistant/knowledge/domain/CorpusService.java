package com.mintwise.assistant.knowledge.domain;

import java.util.List;

import com.mintwise.assistant.knowledge.infra.CorpusReader;
import org.springframework.stereotype.Service;

/** Reads and chunks the whole corpus. Nothing is stored yet; that comes in task A4. */
@Service
public class CorpusService {

	private final CorpusReader reader;

	private final Chunker chunker = new Chunker();

	public CorpusService(CorpusReader reader) {
		this.reader = reader;
	}

	public List<Chunk> chunks() {
		return reader.readAll().stream().flatMap(document -> chunker.chunk(document).stream()).toList();
	}

}
