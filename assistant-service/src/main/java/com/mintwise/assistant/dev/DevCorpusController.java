package com.mintwise.assistant.dev;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.domain.Chunker;
import com.mintwise.assistant.knowledge.domain.CorpusService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dev-only endpoints to check the chunks by eye (task A3). The files are read again on every call, so
 * a change in sources.yaml or the parser shows after a restart without clearing anything.
 */
@RestController
@Profile("dev")
@RequestMapping("/dev/corpus")
public class DevCorpusController {

	private final CorpusService corpusService;

	private final Chunker chunker;

	public DevCorpusController(CorpusService corpusService, Chunker chunker) {
		this.corpusService = corpusService;
		this.chunker = chunker;
	}

	/**
	 * @param belowMinimum chunks under the minimum size: short sections that have no neighbour to
	 *        merge with, for example
	 * @param rateTableChunks every chunk with a table of rates or limits, to compare with the PDF
	 */
	public record Summary(int documents, int chunks, TokenSpread tokens, long belowMinimum, long aboveMaximum,
			Map<String, Long> chunksPerDocument, List<Chunk> rateTableChunks) {
	}

	public record TokenSpread(int min, int p10, int median, int p90, int max) {
	}

	public record Sample(long seed, List<Chunk> chunks) {
	}

	@GetMapping("/summary")
	public Summary summary() {
		List<Chunk> chunks = corpusService.chunks();
		Map<String, Long> perDocument = chunks.stream()
			.collect(Collectors.groupingBy(Chunk::documentId, TreeMap::new, Collectors.counting()));
		List<Integer> sizes = chunks.stream().map(Chunk::tokenCount).sorted().toList();
		return new Summary(perDocument.size(), chunks.size(),
				new TokenSpread(sizes.getFirst(), percentile(sizes, 10), percentile(sizes, 50), percentile(sizes, 90),
						sizes.getLast()),
				sizes.stream().filter(size -> size < chunker.minTokens()).count(),
				sizes.stream().filter(size -> size > chunker.maxTokens()).count(), perDocument,
				chunks.stream().filter(Chunk::rateTable).toList());
	}

	/** @param seed the same seed gives the same sample; missing: a new one, returned with the answer */
	@GetMapping("/sample")
	public Sample sample(@RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
			@RequestParam(required = false) Long seed) {
		long usedSeed = (seed != null) ? seed : new Random().nextInt(1_000_000);
		List<Chunk> chunks = new ArrayList<>(corpusService.chunks());
		Collections.shuffle(chunks, new Random(usedSeed));
		return new Sample(usedSeed, chunks.subList(0, Math.min(size, chunks.size())));
	}

	private static int percentile(List<Integer> sorted, int percent) {
		return sorted.get((sorted.size() - 1) * percent / 100);
	}

}
