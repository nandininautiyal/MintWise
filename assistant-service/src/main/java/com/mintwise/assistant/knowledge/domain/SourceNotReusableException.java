package com.mintwise.assistant.knowledge.domain;

import com.mintwise.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** The publisher doesn't allow reuse (or hasn't said so), so we don't store the source's text. */
public class SourceNotReusableException extends ApiException {

	public SourceNotReusableException(Source source) {
		super(HttpStatus.UNPROCESSABLE_CONTENT, "SOURCE_NOT_REUSABLE", "Source may not be reused",
				"'" + source.id() + "' can't be ingested. Reuse terms: " + source.licenceNote());
	}

}
