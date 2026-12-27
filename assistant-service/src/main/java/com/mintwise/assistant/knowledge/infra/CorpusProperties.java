package com.mintwise.assistant.knowledge.infra;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import com.mintwise.assistant.knowledge.domain.LawTag;
import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The contents of corpus/sources.yaml and corpus/corrections.yaml, bound by Spring Boot. A missing or malformed value stops
 * startup with a message that names it.
 *
 * @param rawDir folder with the downloaded files (git-ignored)
 */
@Validated
@ConfigurationProperties("mintwise.corpus")
public record CorpusProperties(@NotNull Path rawDir, @Valid @NotEmpty List<SourceFile> files,
		@Valid @NotEmpty List<Entry> entries, @Valid List<Exclusion> exclusions, @Valid List<Correction> corrections) {

	public CorpusProperties {
		exclusions = (exclusions != null) ? exclusions : List.of();
		corrections = (corrections != null) ? corrections : List.of();
	}

	/** A unit that must not get into the corpus, because the source is wrong or out of date there. */
	public record Exclusion(@NotBlank String entry, @NotBlank String unit, @NotBlank String reason) {
	}

	/** Restores a symbol that the PDF reader scrambled. Never used to change what the source says. */
	public record Correction(@NotBlank String entry, @NotBlank String unit, @NotBlank String original,
			@NotBlank String corrected, @NotBlank String reason) {
	}

	/**
	 * One downloaded file: a "source" in the database.
	 *
	 * @param licenceNote what the publisher's reuse policy says, with its URL
	 * @param reuseAllowed false: the ingest refuses this source and its file is never read
	 */
	public record SourceFile(@NotBlank String id, @NotBlank String name, @NotBlank String title, @NotBlank String url,
			@NotNull @Pattern(regexp = "[0-9a-f]{64}") String sha256, @NotNull LocalDate downloadedOn,
			@NotBlank String publisher, @NotBlank String licenceNote, @NotNull Boolean reuseAllowed, Layout layout) {

		public SourceFile {
			layout = (layout != null) ? layout : new Layout(null, null, null, null, null, null, null);
		}

	}

	/**
	 * Which part of a PDF page is real text. Positions are in points from the top left corner; a
	 * missing value means "no limit".
	 */
	public record Layout(Float top, Float bottom, Float left, Float right, Float minFontSize, Float maxFontSize,
			List<String> skipFonts) {

		public Layout {
			top = (top != null) ? top : 0f;
			bottom = (bottom != null) ? bottom : Float.MAX_VALUE;
			left = (left != null) ? left : 0f;
			right = (right != null) ? right : Float.MAX_VALUE;
			minFontSize = (minFontSize != null) ? minFontSize : 0f;
			maxFontSize = (maxFontSize != null) ? maxFontSize : Float.MAX_VALUE;
			skipFonts = (skipFonts != null) ? skipFonts : List.of();
		}

	}

	/** How to split an entry into legal units. */
	public enum EntryType {
		/** A section of an Act; units are "(1)", "(2)"... */
		SECTION,
		/** A schedule with numbered paragraphs "1.", "2."... */
		SCHEDULE,
		/** A schedule that is one big table; each kept row is a unit. */
		SCHEDULE_ROWS,
		/** The Finance Act's rate schedule: "Paragraph A" with (I), (II), (III), then "Paragraph B"... */
		RATE_SCHEDULE,
		/** Questions "Q1", "Q2"..., each with its answer. */
		FAQ,
		/** The saved web page of an income-tax rule. */
		HTML_RULE
	}

	/** The law and tax year of one unit, where they differ from the entry's. No tax year: not about one year. */
	public record LawOverride(@NotBlank String unit, @NotNull Law law, String taxYear) {
	}

	/** Keep only these rows of the tables in one unit. */
	public record RowFilter(@NotBlank String unit, @NotEmpty List<String> rows) {
	}

	/**
	 * One document of the corpus.
	 *
	 * @param page PDF page (from 1) where it starts; also used for the citation link
	 * @param section section number in the Act; the parser checks the number and the title in the PDF
	 * @param start text of the first line, when there is no section number to look for
	 * @param end start of the first line that no longer belongs to it; missing: end of the file
	 * @param law default for all units; lawOverrides has the exceptions
	 * @param keep unit labels (or row numbers) to keep; missing: all
	 * @param checkByEye words of the paragraphs with amounts to compare with the PDF, for amounts that
	 *        are not in a rate table
	 */
	public record Entry(@NotBlank String id, @NotBlank String file, Integer page, @NotNull EntryType type,
			@NotBlank String ref, @NotBlank String title, @NotBlank String path, @NotNull Law law, String taxYear,
			@NotBlank String why, String section, String start, String end, List<String> keep,
			@Valid List<RowFilter> keepRows, List<String> checkByEye, @Valid List<LawOverride> lawOverrides) {

		public Entry {
			keep = (keep != null) ? keep : List.of();
			keepRows = (keepRows != null) ? keepRows : List.of();
			checkByEye = (checkByEye != null) ? checkByEye : List.of();
			lawOverrides = (lawOverrides != null) ? lawOverrides : List.of();
		}

		/** The unit's own law and tax year if it has an override, otherwise the entry's. */
		public LawTag lawTag(String unit) {
			return lawOverrides.stream()
				.filter(override -> override.unit().equals(unit))
				.findFirst()
				.map(override -> new LawTag(override.law(), override.taxYear()))
				.orElse(new LawTag(law, taxYear));
		}

		public String headingPath() {
			return path + " > " + fullTitle();
		}

		/** For example "Section 202: New tax regime". */
		public String fullTitle() {
			return title.equals(ref) ? ref : ref + ": " + title;
		}

	}

	public SourceFile file(String id) {
		return files.stream()
			.filter(file -> file.id().equals(id))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("sources.yaml has no file with the id " + id));
	}

}
