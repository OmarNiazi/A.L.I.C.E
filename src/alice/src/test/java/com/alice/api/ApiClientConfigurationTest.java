package com.alice.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiClientConfigurationTest {

    @Test
    void normalizeBaseUrl_trailingSlash_isRemoved() {
        assertEquals("http://localhost:8080",
            ApiClient.normalizeBaseUrl("  http://localhost:8080/  "));
    }

    @Test
    void normalizeBaseUrl_nonHttpUrl_isRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> ApiClient.normalizeBaseUrl("file:///tmp/alice-api"));
    }

    @Test
    void configuredBaseUrl_systemProperty_takesPrecedence() {
        String previous = System.getProperty("alice.api.baseUrl");
        try {
            System.setProperty("alice.api.baseUrl", "http://localhost:9090/");
            assertEquals("http://localhost:9090", ApiClient.configuredBaseUrl());
        } finally {
            if (previous == null) {
                System.clearProperty("alice.api.baseUrl");
            } else {
                System.setProperty("alice.api.baseUrl", previous);
            }
        }
    }
}
