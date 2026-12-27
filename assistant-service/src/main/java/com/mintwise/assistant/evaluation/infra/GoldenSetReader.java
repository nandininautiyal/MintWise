package com.mintwise.assistant.evaluation.infra;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;

import com.mintwise.assistant.evaluation.domain.GoldenEntry;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.FileSystemResource;

/**
 * Reads eval/golden.yaml with the same Spring Boot classes that read sources.yaml. The file is not part of
 * the app's jar, so the caller says where it is.
 */
public final class GoldenSetReader {

	private GoldenSetReader() {
		// static helper only
	}

	/** Fails on a field name it doesn't know, so a typing mistake can't be ignored silently. */
	public static List<GoldenEntry> read(Path file) {
		try {
			var yaml = new YamlPropertySourceLoader().load("golden", new FileSystemResource(file));
			return new Binder(ConfigurationPropertySources.from(yaml))
				.bind("golden.entries", Bindable.listOf(GoldenEntry.class),
						new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
				.get();
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not read the golden set " + file.toAbsolutePath(), ex);
		}
	}

}
