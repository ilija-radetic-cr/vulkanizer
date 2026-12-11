package rs.radionica;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import rs.radionica.error.BusinessException;
import rs.radionica.shared.Rules;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
    @Test void rejectsNegativeAmountsBeforeRounding() {
        assertThrows(BusinessException.class, () -> Rules.money("-0.001"));
    }
    @Test void roundsLineAtTwoDecimals() {
        assertEquals(new BigDecimal("2.01"), Rules.line(new BigDecimal("3"), new BigDecimal("0.67")));
        assertEquals(new BigDecimal("1.01"), Rules.money("1.005"));
    }
    @Test void rejectsInvalidQuantities() {
        assertThrows(BusinessException.class, () -> Rules.line(BigDecimal.ZERO, BigDecimal.TEN));
    }
}
