package com.mintwise.assistant.knowledge.infra;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.ParsedDocument;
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

	public List<ParsedDocument> readAll() {
		CorpusReview review = new CorpusReview(properties);
		List<ParsedDocument> documents = new ArrayList<>();
		for (SourceFile file : properties.files()) {
			List<Entry> entries = properties.entries().stream().filter(entry -> entry.file().equals(file.id())).toList();
			try {
				documents.addAll(read(file, entries, review));
			}
			catch (IOException ex) {
				throw new UncheckedIOException("Could not read " + file.name(), ex);
			}
		}
		return documents;
	}

	private List<ParsedDocument> read(SourceFile file, List<Entry> entries, CorpusReview review) throws IOException {
		byte[] content = verifiedContent(file);
		List<ParsedDocument> documents = new ArrayList<>();
		if (entries.stream().allMatch(entry -> entry.type() == EntryType.HTML_RULE)) {
			String html = new String(content, StandardCharsets.UTF_8);
			entries.forEach(entry -> documents.add(review.apply(entry, new HtmlRuleParser().parse(html, entry))));
			return documents;
		}
		try (PDDocument pdf = Loader.loadPDF(content)) {
			PdfDocumentParser parser = new PdfDocumentParser(pdf, file.layout());
			for (Entry entry : entries) {
				documents.add(review.apply(entry, parser.parse(entry)));
			}
		}
		return documents;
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
