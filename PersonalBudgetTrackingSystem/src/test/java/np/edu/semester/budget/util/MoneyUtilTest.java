package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyUtilTest {

    @Test
    void parsesTypedAmounts() {
        assertEquals(new BigDecimal("1500.00"), MoneyUtil.parse("1500"));
        assertEquals(new BigDecimal("1500.00"), MoneyUtil.parse("1,500"));
        assertEquals(new BigDecimal("1500.50"), MoneyUtil.parse("Rs. 1500.50"));
        assertEquals(new BigDecimal("2500.00"), MoneyUtil.parse("  2500  "));
    }

    @Test
    void rejectsBadTypedAmounts() {
        for (String bad : new String[]{"", "   ", "abc", "-5", "0", "0.00", "1.234", "12345678901", "1e5", "Rs."}) {
            assertThrows(ValidationException.class, () -> MoneyUtil.parse(bad), "should reject '" + bad + "'");
        }
        assertThrows(ValidationException.class, () -> MoneyUtil.parse(null));
    }

    @Test
    void roundsHalfUpToTwoDecimals() {
        assertEquals(new BigDecimal("2.35"), MoneyUtil.scale(new BigDecimal("2.345")));
        assertEquals(new BigDecimal("2.34"), MoneyUtil.scale(new BigDecimal("2.344")));
        assertEquals(new BigDecimal("0.00"), MoneyUtil.scale(null));
    }

    @Test
    void requireAmountChecksRange() {
        assertEquals(new BigDecimal("9999999999.99"), MoneyUtil.requireAmount(MoneyUtil.MAX_AMOUNT, "Amount"));
        assertThrows(ValidationException.class, () -> MoneyUtil.requireAmount(new BigDecimal("0.004"), "Amount"));
        assertThrows(ValidationException.class, () -> MoneyUtil.requireAmount(BigDecimal.ZERO, "Amount"));
        assertThrows(ValidationException.class, () -> MoneyUtil.requireAmount(new BigDecimal("-1"), "Amount"));
        assertThrows(ValidationException.class,
                () -> MoneyUtil.requireAmount(MoneyUtil.MAX_AMOUNT.add(new BigDecimal("0.01")), "Amount"));
        assertThrows(ValidationException.class, () -> MoneyUtil.requireAmount(null, "Amount"));
    }

    @Test
    void percentAndFormat() {
        assertEquals(new BigDecimal("80.00"), MoneyUtil.percent(new BigDecimal("800"), new BigDecimal("1000")));
        assertEquals(new BigDecimal("33.33"), MoneyUtil.percent(BigDecimal.ONE, new BigDecimal("3")));
        assertEquals(new BigDecimal("0.00"), MoneyUtil.percent(BigDecimal.TEN, BigDecimal.ZERO));
        assertEquals("Rs. 1,234.50", MoneyUtil.format(new BigDecimal("1234.5")));
        assertEquals("Rs. 0.00", MoneyUtil.format(null));
    }
}
