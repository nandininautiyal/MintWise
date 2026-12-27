package com.mintwise.assistant.knowledge.infra;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.mintwise.assistant.knowledge.domain.LawTag;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.domain.Source;
import com.mintwise.assistant.knowledge.domain.SourceDocument;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.EntryType;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.SourceFile;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Component;

/**
 * Reads every entry of sources.yaml from the downloaded files, after checking each file's hash, and
 * applies the reviewed corrections and exclusions.
 */
@Component
public class CorpusReader {

	private final CorpusProperties properties;

	public CorpusReader(CorpusProperties properties) {
		this.properties = properties;
	}

	/** Every source we may reuse. The others are never opened. */
	public List<SourceDocument> readAll() {
		return properties.files()
			.stream()
			.filter(SourceFile::reuseAllowed)
			.flatMap(file -> read(file).stream())
			.toList();
	}

	public List<SourceDocument> read(String sourceId) {
		return read(properties.file(sourceId));
	}

	public Optional<Source> source(String sourceId) {
		return properties.files()
			.stream()
			.filter(file -> file.id().equals(sourceId))
			.findFirst()
			.map(file -> new Source(file.id(), file.publisher(), file.title(), file.url(), file.licenceNote(),
					file.reuseAllowed()));
	}

	private List<SourceDocument> read(SourceFile file) {
		List<Entry> entries = properties.entries().stream().filter(entry -> entry.file().equals(file.id())).toList();
		requireDistinctIds(entries);
		try {
			return read(file, entries, new CorpusReview(properties));
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not read " + file.name(), ex);
		}
	}

	private List<SourceDocument> read(SourceFile file, List<Entry> entries, CorpusReview review) throws IOException {
		byte[] content = verifiedContent(file);
		List<SourceDocument> documents = new ArrayList<>();
		if (entries.stream().allMatch(entry -> entry.type() == EntryType.HTML_RULE)) {
			String html = new String(content, StandardCharsets.UTF_8);
			for (Entry entry : entries) {
				documents.add(sourceDocument(file, entry, review.apply(entry, new HtmlRuleParser().parse(html, entry))));
			}
			return documents;
		}
		try (PDDocument pdf = Loader.loadPDF(content)) {
			PdfDocumentParser parser = new PdfDocumentParser(pdf, file.layout());
			for (Entry entry : entries) {
				documents.add(sourceDocument(file, entry, review.apply(entry, parser.parse(entry))));
			}
		}
		return documents;
	}

	private static SourceDocument sourceDocument(SourceFile file, Entry entry, ParsedDocument text) {
		String url = (entry.page() != null) ? file.url() + "#page=" + entry.page() : file.url();
		return new SourceDocument(entry.id(), entry.fullTitle(), url, new LawTag(entry.law(), entry.taxYear()),
				file.downloadedOn(), text);
	}

	/** The id is the document's key in the database, so two entries with the same one would overwrite each other. */
	private static void requireDistinctIds(List<Entry> entries) {
		Set<String> seen = new HashSet<>();
		for (Entry entry : entries) {
			if (!seen.add(entry.id())) {
				throw new CorpusException("sources.yaml has two entries with the id " + entry.id());
			}
		}
	}

	private byte[] verifiedContent(SourceFile file) throws IOException {
		Path path = properties.rawDir().resolve(file.name());
		if (!Files.exists(path)) {
			throw new CorpusException(file.name() + " is not in " + properties.rawDir() + ". Download it from " + file.url());
		}
		byte[] content = Files.readAllBytes(path);
		if (!sha256(content).equals(file.sha256())) {
			throw new CorpusException(file.name() + " is not the version in sources.yaml (different SHA-256). "
					+ "Check what changed, then update the hash and the date there.");
		}
		return content;
	}

	private static String sha256(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Every Java runtime has SHA-256", ex);
		}
	}

}
