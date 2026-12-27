package com.mintwise.assistant.knowledge.domain;

/**
 * What an ingest run has done so far.
 *
 * @param docsTotal documents in the source; null until its file has been read
 */
public record IngestCounts(Integer docsTotal, int docsNew, int docsChanged, int docsUnchanged, int docsSuperseded,
		int chunksWritten) {

	static IngestCounts startingWith(int docsTotal) {
		return new IngestCounts(docsTotal, 0, 0, 0, 0, 0);
	}

	IngestCounts plusNew(int chunks) {
		return new IngestCounts(docsTotal, docsNew + 1, docsChanged, docsUnchanged, docsSuperseded, chunksWritten + chunks);
	}

	IngestCounts plusChanged(int chunks) {
		return new IngestCounts(docsTotal, docsNew, docsChanged + 1, docsUnchanged, docsSuperseded, chunksWritten + chunks);
	}

	IngestCounts plusUnchanged() {
		return new IngestCounts(docsTotal, docsNew, docsChanged, docsUnchanged + 1, docsSuperseded, chunksWritten);
	}

	IngestCounts withSuperseded(int superseded) {
		return new IngestCounts(docsTotal, docsNew, docsChanged, docsUnchanged, superseded, chunksWritten);
	}

}
