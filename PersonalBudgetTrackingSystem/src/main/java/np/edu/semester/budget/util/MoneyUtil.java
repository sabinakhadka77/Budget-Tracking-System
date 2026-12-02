package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The one place that decides how money is handled: BigDecimal, scale 2, HALF_UP,
 * positive, and no larger than the DECIMAL(12,2) column can hold.
 */
public final class MoneyUtil {

    public static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");
    public static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final Pattern TYPED_AMOUNT = Pattern.compile("^\\d{1,10}(\\.\\d{1,2})?$");

    private MoneyUtil() {
    }

    /** Rounds to two decimals (HALF_UP). Null becomes zero. */
    public static BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    /** Parses text typed by a user, e.g. "1,500", "Rs. 1500.50". Rejects anything that is not a positive amount. */
    public static BigDecimal parse(String text) {
        if (text == null || text.isBlank()) {
            throw new ValidationException("Amount is required.");
        }
        String cleaned = text.trim().replaceFirst("(?i)^rs\\.?", "").replace(",", "").replace(" ", "");
        if (!TYPED_AMOUNT.matcher(cleaned).matches()) {
            throw new ValidationException("Enter a valid amount such as 1500 or 1500.50 (at most two decimal places).");
        }
        return requireAmount(new BigDecimal(cleaned), "Amount");
    }

    /** Scales to 2 decimals and checks 0 &lt; value &le; MAX_AMOUNT. */
    public static BigDecimal requireAmount(BigDecimal value, String field) {
        if (value == null) {
            throw new ValidationException(field + " is required.");
        }
        BigDecimal scaled = scale(value);
        if (scaled.signum() <= 0) {
            throw new ValidationException(field + " must be greater than zero.");
        }
        if (scaled.compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException(field + " is too large (maximum is " + format(MAX_AMOUNT) + ").");
        }
        return scaled;
    }

    /** part / whole as a percentage with two decimals; zero when whole is zero. */
    public static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        if (whole == null || whole.signum() == 0) {
            return ZERO;
        }
        return part.multiply(HUNDRED).divide(whole, 2, RoundingMode.HALF_UP);
    }

    /** "Rs. 1,234.50" */
    public static String format(BigDecimal value) {
        return String.format(Locale.US, "Rs. %,.2f", scale(value));
    }
}
