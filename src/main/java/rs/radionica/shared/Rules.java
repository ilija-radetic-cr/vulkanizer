package rs.radionica.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import rs.radionica.error.BusinessException;

public final class Rules {
    private Rules() {}

    public static void require(boolean condition, String message) {
        if (!condition)
            throw new BusinessException(message);
    }

    public static String text(String value, int max) {
        require(value != null && !value.isBlank(), "Popunite obavezna polja.");
        require(value.length() <= max, "Tekst je predugačak.");
        return value.trim();
    }

    public static BigDecimal money(String value) {
        try {
            var raw = new BigDecimal(value);
            require(raw.signum() >= 0 && raw.compareTo(new BigDecimal("9999999999.99")) <= 0,
                    "Neispravan iznos.");
            return raw.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new BusinessException("Unesite ispravan iznos.");
        }
    }

    public static BigDecimal itemTotal(java.util.List<java.util.Map<String,Object>> items) {
        return items.stream().map(item -> line(Values.decimal(item, "quantity"), Values.decimal(item, "price")))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static BigDecimal line(BigDecimal quantity, BigDecimal price) {
        require(quantity.signum() > 0, "Količina mora biti veća od nule.");
        require(price.signum() >= 0, "Cena ne može biti negativna.");
        return quantity.multiply(price).setScale(2, RoundingMode.HALF_UP);
    }
}
