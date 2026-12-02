package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.ValidationException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Stateless input checks shared by the service layer and the UI. */
public final class Validator {

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$");
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 128;
    public static final String PASSWORD_RULE =
            "At least 8 characters, using at least three of: upper case, lower case, digit, symbol.";

    private Validator() {
    }

    /** Trims and checks a required text field. */
    public static String requireText(String value, String field, int maxLength) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            throw new ValidationException(field + " is required.");
        }
        if (v.length() > maxLength) {
            throw new ValidationException(field + " must be at most " + maxLength + " characters.");
        }
        return v;
    }

    /** Trims an optional text field; null becomes an empty string. */
    public static String optionalText(String value, String field, int maxLength) {
        String v = value == null ? "" : value.trim();
        if (v.length() > maxLength) {
            throw new ValidationException(field + " must be at most " + maxLength + " characters.");
        }
        return v;
    }

    /** Lower-cases, trims and validates an email address. */
    public static String requireEmail(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty()) {
            throw new ValidationException("Email is required.");
        }
        if (v.length() > 150 || !EMAIL.matcher(v).matches()) {
            throw new ValidationException("Enter a valid email address.");
        }
        return v;
    }

    public static void requirePassword(char[] password) {
        if (password == null || password.length < MIN_PASSWORD_LENGTH) {
            throw new ValidationException("Password is too short. " + PASSWORD_RULE);
        }
        if (password.length > MAX_PASSWORD_LENGTH) {
            throw new ValidationException("Password must be at most " + MAX_PASSWORD_LENGTH + " characters.");
        }
        boolean upper = false, lower = false, digit = false, symbol = false;
        for (char c : password) {
            if (Character.isUpperCase(c)) upper = true;
            else if (Character.isLowerCase(c)) lower = true;
            else if (Character.isDigit(c)) digit = true;
            else if (!Character.isWhitespace(c)) symbol = true;
        }
        int classes = (upper ? 1 : 0) + (lower ? 1 : 0) + (digit ? 1 : 0) + (symbol ? 1 : 0);
        if (classes < 3) {
            throw new ValidationException("Password is too weak. " + PASSWORD_RULE);
        }
    }

    /** A date must be present and between the years 2000 and 2100. */
    public static LocalDate requireDate(LocalDate date, String field) {
        if (date == null) {
            throw new ValidationException(field + " is required.");
        }
        if (date.getYear() < 2000 || date.getYear() > 2100) {
            throw new ValidationException(field + " must be between the years 2000 and 2100.");
        }
        return date;
    }

    /** Parses yyyy-MM-dd typed by a user. A blank value gives null only when {@code optional}. */
    public static LocalDate parseDate(String text, String field, boolean optional) {
        if (text == null || text.isBlank()) {
            if (optional) {
                return null;
            }
            throw new ValidationException(field + " is required (format yyyy-MM-dd).");
        }
        try {
            return requireDate(LocalDate.parse(text.trim()), field);
        } catch (DateTimeParseException e) {
            throw new ValidationException(field + " must be a valid date in the format yyyy-MM-dd.");
        }
    }
}
