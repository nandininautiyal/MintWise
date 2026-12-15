/**
 * Shared technical plumbing for all MintWise services: error model (RFC 9457 problem details),
 * correlation IDs, security setup, resilience defaults.
 * <p>
 * No domain classes here (no users, transactions, goals...). Putting domain code in a shared
 * library would couple the services back together.
 */
package com.mintwise.common;
