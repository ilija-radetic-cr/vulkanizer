package rs.radionica.web;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import rs.radionica.error.BusinessException;
import rs.radionica.shared.Rules;

public final class FormInput {
    private FormInput() {}

    public static String text(Map<String, String> form, String k) {
        return form.getOrDefault(k, "").trim();
    }

    public static long requiredLong(Map<String, String> form, String k) {
        try {
            return Long.parseLong(text(form, k));
        } catch (NumberFormatException e) {
            throw new BusinessException("Izaberite vrednost: " + k);
        }
    }

    public static Long optionalLong(Map<String, String> form, String k) {
        return text(form, k).isBlank() ? null : requiredLong(form, k);
    }

    public static int version(Map<String, String> form) {
        return (int) requiredLong(form, "version");
    }

    public static UUID requestKey(Map<String, String> form) {
        return UUID.fromString(text(form, "requestKey"));
    }

    public static BigDecimal money(Map<String, String> form, String k) {
        return Rules.money(text(form, k));
    }

    public static String redirectToOrder(long id) {
        return "redirect:/orders/" + id;
    }
}
