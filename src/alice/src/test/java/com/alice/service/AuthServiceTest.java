package com.alice.service;

import com.alice.db.DBConnection;
import com.alice.db.DatabaseIntegrationTest;
import com.alice.model.User;
import org.junit.jupiter.api.*;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
public class AuthServiceTest extends DatabaseIntegrationTest {

    private final AuthService authService = new AuthService();

    // Direct DB access for test cleanup - DBConnection still works for this.
    // AuthService itself no longer uses DBConnection; it goes through the API.
    @BeforeEach
    void cleanUsers() throws SQLException {
        AuthService.logout();
        try (Connection conn = DBConnection.get();
             Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM dbo.AuthenticationSession");
            stmt.execute("DELETE FROM dbo.IdentityAlias");
            stmt.execute("DELETE FROM dbo.Users");
        }
    }

    @AfterEach
    void clearSession() {
        AuthService.logout();
    }

    // -- Login -----------------------------------------------------------------

    @Test
    void login_validCredentials_returnsUserWithCorrectFields() throws Exception {
        authService.register("auth_user1", "password1", "Auth User One", "SENDER");
        AuthService.logout();

        User user = authService.login("auth_user1", "password1");

        assertNotNull(user);
        assertEquals("auth_user1", user.getUsername());
        assertEquals("Auth User One", user.getFriendlyName());
        assertEquals(User.Role.SENDER, user.getRole());
        assertNotNull(user.getPublicKey());
        assertFalse(user.getPublicKey().isEmpty());
    }

    @Test
    void login_wrongPassword_returnsNull() throws Exception {
        authService.register("auth_user2", "password1", "Auth User Two", "COURIER");
        AuthService.logout();

        User user = authService.login("auth_user2", "wrongpassword");

        assertNull(user);
    }

    @Test
    void login_nonexistentUsername_returnsNull() throws Exception {
        User user = authService.login("no_such_user", "anypassword");

        assertNull(user);
    }

    @Test
    void login_successfulLogin_setsCurrentUser() throws Exception {
        authService.register("auth_user3", "password1", "Auth User Three", "RECEIVER");
        AuthService.logout();
        assertNull(AuthService.getCurrentUser());

        authService.login("auth_user3", "password1");

        assertNotNull(AuthService.getCurrentUser());
        assertEquals("auth_user3", AuthService.getCurrentUser().getUsername());
    }

    @Test
    void login_failedLogin_doesNotSetCurrentUser() throws Exception {
        authService.register("auth_user4", "password1", "Auth User Four", "SENDER");
        AuthService.logout();

        authService.login("auth_user4", "wrongpassword");

        assertNull(AuthService.getCurrentUser());
    }

    // -- Register --------------------------------------------------------------

    @Test
    void register_validInput_userCanLoginAfterRegistration() throws Exception {
        authService.register("auth_user5", "securePass1", "Auth User Five", "COURIER");
        AuthService.logout();

        User user = authService.login("auth_user5", "securePass1");

        assertNotNull(user);
        assertEquals("auth_user5", user.getUsername());
        assertEquals(User.Role.COURIER, user.getRole());
    }

    @Test
    void register_duplicateUsername_throwsIllegalArgumentException() throws Exception {
        authService.register("auth_user6", "pass123", "Auth User Six", "SENDER");

        assertThrows(IllegalArgumentException.class, () ->
            authService.register("auth_user6", "pass456", "Auth User Six B", "RECEIVER")
        );
    }

    @Test
    void register_successfulRegistration_setsCurrentUser() throws Exception {
        authService.register("auth_user7", "pass123", "Auth User Seven", "RECEIVER");

        assertNotNull(AuthService.getCurrentUser());
        assertEquals("auth_user7", AuthService.getCurrentUser().getUsername());
        assertEquals(User.Role.RECEIVER, AuthService.getCurrentUser().getRole());
        assertEquals("Auth User Seven", AuthService.getCurrentUser().getFriendlyName());
    }

    @Test
    void register_successfulRegistration_setsPrivateKey() throws Exception {
        authService.register("auth_user8", "pass123", "Auth User Eight", "SENDER");

        assertNotNull(AuthService.getCurrentPrivateKey());
        assertFalse(AuthService.getCurrentPrivateKey().isEmpty());
    }

    // -- Logout / Session teardown ---------------------------------------------

    @Test
    void logout_afterLogin_clearsCurrentUser() throws Exception {
        authService.register("auth_user9", "pass123", "Auth User Nine", "SENDER");
        assertNotNull(AuthService.getCurrentUser());

        AuthService.logout();

        assertNull(AuthService.getCurrentUser());
    }

    @Test
    void logout_afterRegister_clearsPrivateKey() throws Exception {
        authService.register("auth_user10", "pass123", "Auth User Ten", "COURIER");
        assertNotNull(AuthService.getCurrentPrivateKey());

        AuthService.logout();

        assertNull(AuthService.getCurrentPrivateKey());
    }
}














