package rs.radionica.orders;

import static rs.radionica.shared.Values.decimal;
import static rs.radionica.shared.Values.str;

import java.util.Map;

/** The link opens the normal form; the service still validates the submitted action. */
public record OrderStep(String label, String target, String state) {
    private static OrderStep action(String label, String target) {
        return new OrderStep(label, target, null);
    }

    public static OrderStep forOrder(Map<String, Object> order, boolean reception, boolean owner,
            boolean canWork, long pending, long unfinished, boolean hasWork, boolean needsIssue) {
        String status = str(order, "status");
        boolean storage = Boolean.TRUE.equals(order.get("storage_only"));
        if ("HANDED".equals(status)) {
            if (reception && decimal(order, "due").signum() > 0)
                return action("Evidentiraj uplatu", "payment");
            if (decimal(order, "due").signum() < 0)
                return owner ? action("Proveri povraćaj", "finance")
                             : action("Čeka se odluka vlasnika o povraćaju", null);
            return action("Pogledaj istoriju predaje", "history");
        }
        if ("CANCELLED".equals(status))
            return action("Pogledaj istoriju naloga", "history");
        if (pending > 0)
            return reception ? action("Zabeleži odluku kupca", "items")
                             : action("Čeka se odluka kupca", null);
        if ("READY".equals(status)) {
            if (Boolean.TRUE.equals(order.get("bill_needs_revision"))) {
                return owner ? action("Zaključi novi obračun", "bill")
                             : action("Čeka se obračun vlasnika", null);
            }
            if (order.get("bill_id") == null && reception)
                return action("Zaključi obračun", "bill");
            if (needsIssue && canWork)
                return action("Evidentiraj izdavanje kompleta", "movement");
            if (!reception)
                return action("Prijem završava obračun i predaju", null);
            int balance = decimal(order, "due").signum();
            if (balance > 0)
                return action("Evidentiraj uplatu", "payment");
            if (balance < 0)
                return owner ? action("Proveri povraćaj", "finance")
                             : action("Čeka se odluka vlasnika o povraćaju", null);
            return action("Potvrdi predaju", "handover");
        }
        if (!canWork)
            return action("Za rad na nalogu obratite se prijemu", null);
        if (hasWork && unfinished == 0)
            return new OrderStep("Označi kao spremno", "workflow", "READY");
        if (storage)
            return action("Evidentiraj kretanje kompleta", "movement");
        if ("WAITING".equals(status) && !Boolean.TRUE.equals(order.get("dispatched"))) {
            if (unfinished == 0)
                return action("Dodaj dogovorenu uslugu", "add-service");
            if (order.get("mechanic_id") == null)
                return action("Dodeli majstora", "assignment");
            return action("Predaj majstoru", "dispatch");
        }
        if (unfinished == 0 && !hasWork)
            return reception ? action("Otkaži posetu bez izvršenog rada", "cancel")
                             : action("Obavestite prijem da nema izvršenog rada", null);
        if ("WAITING".equals(status))
            return new OrderStep("Započni rad", "workflow", "WORKING");
        if ("PAUSED".equals(status))
            return new OrderStep("Nastavi rad", "workflow", "WORKING");
        return action("Označi izvršene usluge", "items");
    }
}
