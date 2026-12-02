package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.AuthenticationException;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.support.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {

    private TestEnv env;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
    }

    @Test
    void registerStoresHashNotPasswordAndSeedsCategories() {
        User u = env.register("a@example.com");
        assertTrue(u.id() > 0);
        assertFalse(u.passwordHash().contains("Passw0rd!"));
        assertEquals(CategoryService.DEFAULT_INCOME.size() + CategoryService.DEFAULT_EXPENSE.size(),
                env.ctx.categories().list(u.id(), true).size());
        assertEquals(1L, env.store.auditEntries().stream().filter(e -> e.action().equals("REGISTER")).count());
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() {
        env.register("a@example.com");
        ValidationException e = assertThrows(ValidationException.class, () -> env.register("A@Example.com"));
        assertTrue(e.getMessage().contains("already exists"));
    }

    @Test
    void weakPasswordAndBadEmailAreRejected() {
        assertThrows(ValidationException.class, () -> env.ctx.auth().register("Sabin", "a@example.com", "weak".toCharArray()));
        assertThrows(ValidationException.class, () -> env.ctx.auth().register("Sabin", "not-an-email", TestEnv.PASSWORD.clone()));
        assertThrows(ValidationException.class, () -> env.ctx.auth().register("  ", "a@example.com", TestEnv.PASSWORD.clone()));
    }

    @Test
    void loginSucceedsWithCorrectCredentials() {
        User registered = env.register("a@example.com");
        User loggedIn = env.ctx.auth().login(" A@example.com ", TestEnv.PASSWORD.clone());
        assertEquals(registered.id(), loggedIn.id());
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameMessage() {
        env.register("a@example.com");
        AuthenticationException wrong = assertThrows(AuthenticationException.class,
                () -> env.ctx.auth().login("a@example.com", "Wrong1234!".toCharArray()));
        AuthenticationException unknown = assertThrows(AuthenticationException.class,
                () -> env.ctx.auth().login("nobody@example.com", "Wrong1234!".toCharArray()));
        assertEquals(wrong.getMessage(), unknown.getMessage());
        assertThrows(AuthenticationException.class, () -> env.ctx.auth().login("", TestEnv.PASSWORD.clone()));
    }

    @Test
    void fiveWrongPasswordsLockTheAccountThenItUnlocksWithTime() {
        env.register("a@example.com");
        char[] wrong = "Wrong1234!".toCharArray();
        for (int i = 1; i < AuthService.MAX_ATTEMPTS; i++) {
            AuthenticationException e = assertThrows(AuthenticationException.class,
                    () -> env.ctx.auth().login("a@example.com", wrong));
            assertFalse(e.getMessage().contains("locked"), "attempt " + i + " must not lock yet");
        }
        AuthenticationException fifth = assertThrows(AuthenticationException.class,
                () -> env.ctx.auth().login("a@example.com", wrong));
        assertTrue(fifth.getMessage().contains("locked"));

        // even the correct password is refused while locked
        AuthenticationException whileLocked = assertThrows(AuthenticationException.class,
                () -> env.ctx.auth().login("a@example.com", TestEnv.PASSWORD.clone()));
        assertTrue(whileLocked.getMessage().contains("locked"));

        env.clock.advance(Duration.ofMinutes(AuthService.LOCK_MINUTES).plusSeconds(1));
        assertEquals("a@example.com", env.ctx.auth().login("a@example.com", TestEnv.PASSWORD.clone()).email());
    }

    @Test
    void successfulLoginResetsTheFailureCounter() {
        env.register("a@example.com");
        char[] wrong = "Wrong1234!".toCharArray();
        for (int i = 0; i < 4; i++) {
            assertThrows(AuthenticationException.class, () -> env.ctx.auth().login("a@example.com", wrong));
        }
        env.ctx.auth().login("a@example.com", TestEnv.PASSWORD.clone());
        // four more failures after the reset must not lock the account
        for (int i = 0; i < 4; i++) {
            AuthenticationException e = assertThrows(AuthenticationException.class,
                    () -> env.ctx.auth().login("a@example.com", wrong));
            assertFalse(e.getMessage().contains("locked"));
        }
    }

    @Test
    void changePasswordNeedsCurrentPasswordAndAppliesPolicy() {
        User u = env.register("a@example.com");
        assertThrows(AuthenticationException.class,
                () -> env.ctx.auth().changePassword(u.id(), "Wrong1234!".toCharArray(), "NewPassw0rd!".toCharArray()));
        assertThrows(ValidationException.class,
                () -> env.ctx.auth().changePassword(u.id(), TestEnv.PASSWORD.clone(), "weak".toCharArray()));
        env.ctx.auth().changePassword(u.id(), TestEnv.PASSWORD.clone(), "NewPassw0rd!".toCharArray());
        assertThrows(AuthenticationException.class, () -> env.ctx.auth().login("a@example.com", TestEnv.PASSWORD.clone()));
        env.ctx.auth().login("a@example.com", "NewPassw0rd!".toCharArray());
    }

    @Test
    void profileUpdateKeepsEmailsUnique() {
        User a = env.register("a@example.com");
        env.register("b@example.com");
        assertThrows(ValidationException.class, () -> env.ctx.auth().updateProfile(a.id(), "Sabin", "b@example.com"));
        User updated = env.ctx.auth().updateProfile(a.id(), "Sabin K", "  New@Example.com ");
        assertEquals("new@example.com", updated.email());
        env.ctx.auth().login("new@example.com", TestEnv.PASSWORD.clone());
    }
}
