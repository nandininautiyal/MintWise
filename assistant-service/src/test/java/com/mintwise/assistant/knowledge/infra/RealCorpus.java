package com.mintwise.assistant.knowledge.infra;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.domain.CorpusService;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** The real sources.yaml, corrections.yaml and the downloaded files, for tests that only run where those files exist. */
final class RealCorpus {

	/** Tests run in the module folder; the files are in the repository root. */
	private static final Path RAW_DIR = Path.of("../corpus/raw");

	private RealCorpus() {
		// static helper only
	}

	static boolean isDownloaded() {
		return Files.isDirectory(RAW_DIR);
	}

	static List<Chunk> chunks() throws IOException {
		StandardEnvironment environment = new StandardEnvironment();
		for (String file : List.of("sources", "corrections")) {
			new YamlPropertySourceLoader().load(file, new ClassPathResource("corpus/" + file + ".yaml"))
				.forEach(environment.getPropertySources()::addLast);
		}
		environment.getPropertySources()
			.addLast(new MapPropertySource("raw-dir", Map.of("mintwise.corpus.raw-dir", RAW_DIR.toString())));
		CorpusProperties properties = Binder.get(environment).bind("mintwise.corpus", CorpusProperties.class).get();
		return new CorpusService(new CorpusReader(properties)).chunks();
	}

}
