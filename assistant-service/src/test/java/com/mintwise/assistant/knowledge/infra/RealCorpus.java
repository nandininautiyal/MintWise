package com.mintwise.assistant.knowledge.infra;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.domain.Chunker;
import com.mintwise.assistant.knowledge.domain.CorpusService;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.ResourcePropertySource;

/** The real sources.yaml, corrections.yaml and the downloaded files, for tests that only run where those files exist. */
public final class RealCorpus {

	/** Tests run in the module folder; the files are in the repository root. */
	private static final Path RAW_DIR = Path.of("../corpus/raw");

	private RealCorpus() {
		// static helper only
	}

	public static boolean isDownloaded() {
		return Files.isDirectory(RAW_DIR);
	}

	public static List<Chunk> chunks() throws IOException {
		return new CorpusService(new CorpusReader(properties()), chunker()).chunks();
	}

	/** The app's own chunk size. Environment variables go first, as in the app, to try another size. */
	public static Chunker chunker() throws IOException {
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources().addLast(new ResourcePropertySource("classpath:application.properties"));
		return new Chunker(environment.getRequiredProperty("mintwise.chunking.min-tokens", Integer.class),
				environment.getRequiredProperty("mintwise.chunking.max-tokens", Integer.class));
	}

	/** Works without the downloaded files: the two yaml files are in Git. */
	public static CorpusProperties properties() throws IOException {
		StandardEnvironment environment = new StandardEnvironment();
		for (String file : List.of("sources", "corrections")) {
			new YamlPropertySourceLoader().load(file, new ClassPathResource("corpus/" + file + ".yaml"))
				.forEach(environment.getPropertySources()::addLast);
		}
		environment.getPropertySources()
			.addLast(new MapPropertySource("raw-dir", Map.of("mintwise.corpus.raw-dir", RAW_DIR.toString())));
		return Binder.get(environment).bind("mintwise.corpus", CorpusProperties.class).get();
	}

}
