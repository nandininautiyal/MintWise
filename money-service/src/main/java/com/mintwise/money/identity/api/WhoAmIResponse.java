package com.mintwise.money.identity.api;

import java.util.List;

/**
 * @param subject the token's {@code sub} claim
 * @param scopes the token's scopes, without Spring's {@code SCOPE_} prefix, sorted
 */
public record WhoAmIResponse(String subject, List<String> scopes) {
}
