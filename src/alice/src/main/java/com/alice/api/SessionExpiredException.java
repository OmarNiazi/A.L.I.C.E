package com.alice.api;

import java.io.IOException;

/** Raised when a protected API request has no usable bearer session. */
public final class SessionExpiredException extends IOException {

    private final int statusCode;
    private final String responseBody;

    public SessionExpiredException(int statusCode, String responseBody) {
        super("Authentication required (" + statusCode + "): "
            + (responseBody == null ? "" : responseBody));
        this.statusCode = statusCode;
        this.responseBody = responseBody == null ? "" : responseBody;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getResponseBody() {
        return responseBody;
    }
}
