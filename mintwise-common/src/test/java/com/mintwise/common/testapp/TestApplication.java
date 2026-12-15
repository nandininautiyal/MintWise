package com.mintwise.common.testapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A tiny Spring Boot app that exists only for this library's tests. It scans only this package
 * (so it finds {@link ThrowingController}). The library's beans arrive through
 * auto-configuration, exactly as they do in a real service.
 */
@SpringBootApplication
public class TestApplication {

}
