package com.alice.api.service;

import com.alice.api.db.UserDAO;
import com.alice.api.dto.RegisterResponse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class AuthServiceTest {

    @Test
    void register_allowedRole_isNormalizedAndPersisted() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        when(userDAO.usernameExists("sender1")).thenReturn(false);
        AuthService service = new AuthService(userDAO);

        RegisterResponse result = service.register(
            "sender1", "secret1", "Sender One", " sender ");

        assertEquals("SENDER", result.getUser().getRole());
        verify(userDAO).register(
            anyString(), eq("sender1"), anyString(), eq("Sender One"), eq("SENDER"));
    }

    @Test
    void register_adminSelfRegistration_isRejectedBeforeDatabaseAccess() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        AuthService service = new AuthService(userDAO);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> service.register("admin2", "secret1", "Admin Two", "ADMIN"));

        assertEquals("Role must be SENDER, COURIER, or RECEIVER.", error.getMessage());
        verify(userDAO, never()).usernameExists(anyString());
    }

    @Test
    void register_unknownRole_isRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> AuthService.validateRegistrationInput(
                "user", "secret1", "User", "OWNER"));
    }

    @Test
    void register_missingRole_isRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> AuthService.validateRegistrationInput(
                "user", "secret1", "User", null));
    }

    @Test
    void register_shortPassword_isRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> AuthService.validateRegistrationInput(
                "user", "short", "User", "SENDER"));
    }

    @Test
    void register_databaseWidthViolations_areRejectedAtBoundary() {
        assertThrows(IllegalArgumentException.class,
            () -> AuthService.validateRegistrationInput(
                "u".repeat(51), "secret1", "User", "SENDER"));
        assertThrows(IllegalArgumentException.class,
            () -> AuthService.validateRegistrationInput(
                "user", "secret1", "N".repeat(101), "SENDER"));
    }
}
