package com.alice.api;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Process-memory storage for the desktop client's bearer credential.
 *
 * <p>The token is deliberately never persisted. The immutable state object and
 * atomic reference make access safe from the JavaFX background task threads.</p>
 */
public final class BearerTokenStore {

    private static final AtomicReference<TokenState> CURRENT = new AtomicReference<>();
    private static final CopyOnWriteArrayList<Runnable> EXPIRY_LISTENERS =
        new CopyOnWriteArrayList<>();

    private BearerTokenStore() {}

    public static void store(String accessToken, long expiresAtEpochSeconds) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token must not be blank");
        }
        if (expiresAtEpochSeconds <= 0) {
            throw new IllegalArgumentException("Access-token expiry must be positive");
        }
        CURRENT.set(new TokenState(accessToken.strip(), expiresAtEpochSeconds));
    }

    public static void clear() {
        CURRENT.set(null);
    }

    public static boolean hasToken() {
        return CURRENT.get() != null;
    }

    public static long expiresAtEpochSeconds() {
        TokenState state = CURRENT.get();
        return state == null ? 0 : state.expiresAtEpochSeconds();
    }

    static TokenState snapshot() {
        return CURRENT.get();
    }

    public static void addSessionExpiredListener(Runnable listener) {
        if (listener == null) {
            throw new IllegalArgumentException("Session-expired listener must not be null");
        }
        EXPIRY_LISTENERS.addIfAbsent(listener);
    }

    public static void removeSessionExpiredListener(Runnable listener) {
        EXPIRY_LISTENERS.remove(listener);
    }

    static boolean clearIfCurrent(String accessToken) {
        while (true) {
            TokenState state = CURRENT.get();
            if (state == null || !state.accessToken().equals(accessToken)) {
                return false;
            }
            if (CURRENT.compareAndSet(state, null)) {
                return true;
            }
        }
    }

    static void notifySessionExpired() {
        for (Runnable listener : EXPIRY_LISTENERS) {
            try {
                listener.run();
            } catch (RuntimeException ignored) {
                // One consumer must not prevent the other session layers from clearing.
            }
        }
    }

    static record TokenState(String accessToken, long expiresAtEpochSeconds) {}
}
