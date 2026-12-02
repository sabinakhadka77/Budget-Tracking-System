package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidatorAndPasswordTest {

    @Test
    void passwordPolicy() {
        Validator.requirePassword("Passw0rd".toCharArray());      // upper + lower + digit
        Validator.requirePassword("abc123!!".toCharArray());      // lower + digit + symbol
        for (String bad : new String[]{"short1A", "alllowercase", "ALLUPPERCASE1", "12345678", "password"}) {
            assertThrows(ValidationException.class, () -> Validator.requirePassword(bad.toCharArray()),
                    "should reject " + bad);
        }
        assertThrows(ValidationException.class, () -> Validator.requirePassword(null));
        assertThrows(ValidationException.class, () -> Validator.requirePassword("Aa1!".repeat(40).toCharArray()));
    }

    @Test
    void emailIsNormalisedAndChecked() {
        assertEquals("sabin@example.com", Validator.requireEmail("  Sabin@Example.COM "));
        for (String bad : new String[]{"", "plain", "a@b", "a@@b.com", "a b@c.com", "@c.com"}) {
            assertThrows(ValidationException.class, () -> Validator.requireEmail(bad), "should reject " + bad);
        }
    }

    @Test
    void textAndDateHelpers() {
        assertEquals("Food", Validator.requireText("  Food ", "Name", 10));
        assertThrows(ValidationException.class, () -> Validator.requireText("   ", "Name", 10));
        assertThrows(ValidationException.class, () -> Validator.requireText("12345678901", "Name", 10));
        assertEquals("", Validator.optionalText(null, "Note", 10));
        assertEquals(LocalDate.of(2026, 11, 1), Validator.parseDate("2026-11-01", "Date", false));
        assertNull(Validator.parseDate("  ", "Date", true));
        assertThrows(ValidationException.class, () -> Validator.parseDate("", "Date", false));
        assertThrows(ValidationException.class, () -> Validator.parseDate("01/11/2026", "Date", false));
        assertThrows(ValidationException.class, () -> Validator.parseDate("2026-02-30", "Date", false));
        assertThrows(ValidationException.class, () -> Validator.parseDate("1999-12-31", "Date", false));
    }

    @Test
    void passwordsAreSaltedAndVerifiable() {
        PasswordUtil util = new PasswordUtil(1000);
        char[] pw = "Passw0rd!".toCharArray();
        String a = util.hash(pw);
        String b = util.hash(pw);
        assertNotEquals(a, b, "each hash must use its own salt");
        assertTrue(a.startsWith("pbkdf2_sha256$1000$"));
        assertFalse(a.contains("Passw0rd!"), "the plain password must never appear in the hash");
        assertTrue(util.verify(pw, a));
        assertTrue(util.verify(pw, b));
        assertFalse(util.verify("passw0rd!".toCharArray(), a));
        assertFalse(util.verify(pw, "garbage"));
        assertFalse(util.verify(pw, null));
        assertFalse(util.verify(pw, "pbkdf2_sha256$x$y$z"));
    }

    @Test
    void verifyUsesIterationCountStoredInTheHash() {
        char[] pw = "Passw0rd!".toCharArray();
        String old = new PasswordUtil(500).hash(pw);
        assertTrue(new PasswordUtil(2000).verify(pw, old));
    }
}
