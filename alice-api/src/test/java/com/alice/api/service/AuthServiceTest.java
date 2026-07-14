package com.alice.api.service;

import com.alice.api.db.UserDAO;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.model.User;
import com.alice.api.util.CryptoUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class AuthServiceTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @Test
    void register_allowedRole_isNormalizedAndPersisted() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        when(userDAO.usernameExists("sender1")).thenReturn(false);
        AuthService service = new AuthService(userDAO, encoder);

        RegisterResponse result = service.register(
            "sender1", "secret1", "Sender One", " sender ");

        assertEquals("SENDER", result.getUser().getRole());
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(userDAO).register(
            anyString(), eq("sender1"), hash.capture(), eq("Sender One"), eq("SENDER"));
        assertTrue(encoder.matches("secret1", hash.getValue()));
        assertNotEquals(CryptoUtil.sha256("secret1"), hash.getValue());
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

    @Test
    void login_bcryptPassword_returnsCurrentUserWithoutUpgrade() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        String hash = encoder.encode("secret1");
        when(userDAO.findForLogin("sender1"))
            .thenReturn(new UserDAO.LoginRecord(activeUser(), hash));
        AuthService service = new AuthService(userDAO, encoder);

        UserResponse result = service.login("sender1", "secret1");

        assertNotNull(result);
        assertEquals("sender-pk", result.getPublicKey());
        assertEquals("ACTIVE", result.getAccountStatus());
        verify(userDAO, never()).upgradePasswordHash(anyString(), anyString(), anyString());
    }

    @Test
    void login_legacySha256Password_isAcceptedAndUpgradedImmediately() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        String legacyHash = CryptoUtil.sha256("secret1");
        when(userDAO.findForLogin("sender1"))
            .thenReturn(new UserDAO.LoginRecord(activeUser(), legacyHash));
        AuthService service = new AuthService(userDAO, encoder);

        UserResponse result = service.login("sender1", "secret1");

        assertNotNull(result);
        ArgumentCaptor<String> upgradedHash = ArgumentCaptor.forClass(String.class);
        verify(userDAO).upgradePasswordHash(
            eq("sender-pk"), eq(legacyHash), upgradedHash.capture());
        assertTrue(encoder.matches("secret1", upgradedHash.getValue()));
        assertFalse(upgradedHash.getValue().matches("[0-9a-fA-F]{64}"));
    }

    @Test
    void login_wrongLegacyPassword_isRejectedWithoutUpgrade() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        when(userDAO.findForLogin("sender1")).thenReturn(
            new UserDAO.LoginRecord(activeUser(), CryptoUtil.sha256("secret1")));
        AuthService service = new AuthService(userDAO, encoder);

        assertNull(service.login("sender1", "wrong-password"));
        verify(userDAO, never()).upgradePasswordHash(anyString(), anyString(), anyString());
    }

    @Test
    void login_malformedStoredHash_isRejectedWithoutLeakingEncoderError() throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        when(userDAO.findForLogin("sender1"))
            .thenReturn(new UserDAO.LoginRecord(activeUser(), "not-a-password-hash"));
        AuthService service = new AuthService(userDAO, encoder);

        assertNull(service.login("sender1", "secret1"));
        verify(userDAO, never()).upgradePasswordHash(anyString(), anyString(), anyString());
    }

    @Test
    void login_legacyPasswordOverBcryptLimit_isAcceptedAndMigratedWithoutTruncation()
            throws Exception {
        UserDAO userDAO = mock(UserDAO.class);
        String longPassword = "x".repeat(73);
        String legacyHash = CryptoUtil.sha256(longPassword);
        when(userDAO.findForLogin("sender1"))
            .thenReturn(new UserDAO.LoginRecord(activeUser(), legacyHash));
        AuthService service = new AuthService(userDAO, encoder);

        assertNotNull(service.login("sender1", longPassword));

        ArgumentCaptor<String> upgraded = ArgumentCaptor.forClass(String.class);
        verify(userDAO).upgradePasswordHash(
            eq("sender-pk"), eq(legacyHash), upgraded.capture());
        assertTrue(upgraded.getValue().startsWith("{bcrypt-sha256}"));
        assertTrue(encoder.matches(
            CryptoUtil.sha256(longPassword),
            upgraded.getValue().substring("{bcrypt-sha256}".length())));

        UserDAO migratedUserDAO = mock(UserDAO.class);
        when(migratedUserDAO.findForLogin("sender1"))
            .thenReturn(new UserDAO.LoginRecord(activeUser(), upgraded.getValue()));
        AuthService migratedService = new AuthService(migratedUserDAO, encoder);
        assertNotNull(migratedService.login("sender1", longPassword));
    }

    private User activeUser() {
        return new User(
            "sender-pk", "sender1", "Sender One",
            User.Role.SENDER, User.AccountStatus.ACTIVE);
    }
}
