package com.mintwise.assistant.knowledge.infra;

import java.util.List;
import java.util.stream.Stream;

import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Correction;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Exclusion;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.LawOverride;

/**
 * Applies the decisions a person made about the parsed text: corrections.yaml, then the keep lists and
 * the exclusions of sources.yaml. A decision that doesn't match the text any more is an error, so it can
 * never be skipped silently.
 */
class CorpusReview {

	private final CorpusProperties properties;

	CorpusReview(CorpusProperties properties) {
		this.properties = properties;
		List<String> known = properties.entries().stream().map(Entry::id).toList();
		Stream.concat(properties.exclusions().stream().map(Exclusion::entry),
				properties.corrections().stream().map(Correction::entry))
			.filter(id -> !known.contains(id))
			.findFirst()
			.ifPresent(id -> {
				throw new CorpusException("An exclusion or correction names the unknown entry " + id);
			});
	}

	ParsedDocument apply(Entry entry, ParsedDocument document) {
		List<LegalUnit> units = document.units();
		for (Correction correction : properties.corrections()) {
			if (correction.entry().equals(entry.id())) {
				units = corrected(units, correction);
			}
		}
		units = markedForChecking(units, entry);
		return new ParsedDocument(document.id(), document.ref(), document.headingPath(), selected(units, entry));
	}

	private static List<LegalUnit> corrected(List<LegalUnit> units, Correction correction) {
		long matches = units.stream()
			.filter(unit -> plain(unit.label()).equals(correction.unit()))
			.flatMap(unit -> unit.paragraphs().stream())
			.filter(paragraph -> paragraph.text().contains(correction.original()))
			.count();
		if (matches != 1) {
			throw new CorpusException(correction.entry() + " " + correction.unit() + ": the text to correct, \""
					+ correction.original() + "\", was found in " + matches + " paragraphs instead of 1");
		}
		return units.stream()
			.map(unit -> plain(unit.label()).equals(correction.unit()) ? corrected(unit, correction) : unit)
			.toList();
	}

	private static LegalUnit corrected(LegalUnit unit, Correction correction) {
		return unit.withParagraphs(unit.paragraphs()
			.stream()
			.map(paragraph -> new Paragraph(paragraph.kind(),
					paragraph.text().replace(correction.original(), correction.corrected())))
			.toList());
	}

	/** Amounts outside a rate table, such as the rebate, are marked like a rate row. */
	private static List<LegalUnit> markedForChecking(List<LegalUnit> units, Entry entry) {
		for (String words : entry.checkByEye()) {
			if (units.stream().flatMap(unit -> unit.paragraphs().stream()).noneMatch(p -> p.text().contains(words))) {
				throw new CorpusException(entry.id() + ": check-by-eye text \"" + words + "\" was not found");
			}
		}
		return units.stream()
			.map(unit -> unit.withParagraphs(unit.paragraphs().stream().map(paragraph -> marked(paragraph, entry)).toList()))
			.toList();
	}

	private static Paragraph marked(Paragraph paragraph, Entry entry) {
		boolean check = entry.checkByEye().stream().anyMatch(words -> paragraph.text().contains(words));
		return check ? new Paragraph(Paragraph.Kind.RATE_ROW, paragraph.text()) : paragraph;
	}

	private List<LegalUnit> selected(List<LegalUnit> units, Entry entry) {
		List<String> found = units.stream().map(unit -> plain(unit.label())).toList();
		if (!found.containsAll(entry.keep())) {
			throw new CorpusException(entry.id() + ": sources.yaml keeps " + entry.keep() + ", found only " + found);
		}
		List<String> excluded = properties.exclusions()
			.stream()
			.filter(exclusion -> exclusion.entry().equals(entry.id()))
			.map(Exclusion::unit)
			.toList();
		if (!found.containsAll(excluded)) {
			throw new CorpusException(entry.id() + ": sources.yaml excludes " + excluded + ", found only " + found);
		}
		if (entry.keep().stream().anyMatch(excluded::contains)) {
			throw new CorpusException(entry.id() + ": sources.yaml both keeps and excludes one of " + excluded);
		}
		List<LegalUnit> selected = units.stream()
			.filter(unit -> entry.keep().isEmpty() || entry.keep().contains(plain(unit.label())))
			.filter(unit -> !excluded.contains(plain(unit.label())))
			.toList();
		List<String> left = selected.stream().map(unit -> plain(unit.label())).toList();
		List<String> retagged = entry.lawOverrides().stream().map(LawOverride::unit).toList();
		if (!left.containsAll(retagged)) {
			throw new CorpusException(entry.id() + ": law-overrides names " + retagged + ", but only " + left + " are kept");
		}
		return selected;
	}

	/** "(1)" and "Sl. No. 1" are written as "1" in the YAML files. */
	static String plain(String label) {
		return label.replaceFirst("^(?:\\((\\d+)\\)|Sl\\. No\\. (\\d+))$", "$1$2");
	}

}
