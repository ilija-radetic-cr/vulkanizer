package rs.radionica.billing;

import static rs.radionica.shared.Values.decimal;
import static rs.radionica.shared.Values.id;
import static rs.radionica.shared.Values.str;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.orders.OrderService;
import rs.radionica.billing.repository.BillingRepository;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.Rules;

@Service
public class BillingService {
    private final BillingRepository billingRepository;
    private final Audit audit;
    private final OrderService orders;

    public BillingService(BillingRepository billingRepository, Audit audit, OrderService orders) {
        this.billingRepository = billingRepository;
        this.audit = audit;
        this.orders = orders;
    }

    @JdbiTransaction
    public long close(long id, int version, BigDecimal discount, String reason, BigDecimal correctedTotal) {
        var o = orders.lock(id);
        Rules.require(id(o, "version") == version, "Nalog je izmenjen.");
        Rules.require(Set.of("READY", "HANDED").contains(str(o, "status")), "Najpre završite posao.");
        orders.requireResolvedItems(id);
        var revision = billingRepository.lastRevision(id) + 1;
        if (revision > 1) {
            Actor.ownerOnly();
            Rules.text(reason, 1000);
        }
        if (discount.signum() > 0) {
            Actor.ownerOnly();
            Rules.text(reason, 1000);
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        StringBuilder snapshot = new StringBuilder(str(o, "subject") + "\n" + str(o, "contact") + "\n");
        for (var i : billingRepository.billableItems(id)) {
            var total = Rules.line(decimal(i, "quantity"), decimal(i, "price"));
            subtotal = subtotal.add(total);
            snapshot.append(str(i, "description"))
                    .append(" · ")
                    .append(i.get("quantity"))
                    .append(" ")
                    .append(i.get("unit"))
                    .append(" × ")
                    .append(i.get("price"))
                    .append(" = ")
                    .append(total)
                    .append(" RSD\n");
        }
        BigDecimal total = subtotal.subtract(discount);
        if (correctedTotal != null) {
            Rules.require(revision > 1, "Korekcija zahteva prethodni obračun.");
            total = correctedTotal;
            subtotal = total;
            discount = BigDecimal.ZERO;
            snapshot.append("Korigovan ukupan iznos: ").append(total).append(" RSD. Razlog: ").append(reason);
        }
        Rules.require(discount.signum() >= 0 && total.signum() >= 0, "Popust ne može biti veći od obračuna.");
        if ("HANDED".equals(o.get("status")) && total.compareTo(decimal(billingRepository.balance(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Obračun nije dostupan.")), "paid")) > 0) {
            Rules.require(o.get("customer_id") != null,
                    "Za dodatnu obavezu potreban je identifikovan kupac.");
            if (!Boolean.TRUE.equals(o.get("has_contact")))
                Rules.require(billingRepository.fillCustomerContact(id) == 1,
                        "Za dodatnu obavezu upišite telefon ili e-mail u karticu kupca.");
        }
        long bill = billingRepository.insertBill(
                id, revision, subtotal, discount, total, reason, Actor.name(), snapshot.toString());
        billingRepository.markBillCurrent(id);
        audit.log("order", id, "BILL", revision + " / " + total + " / " + reason);
        return bill;
    }

    @JdbiTransaction
    public void pay(long id, UUID key, BigDecimal amount, String method) {
        pay(id, key, amount, method, null);
    }

    @JdbiTransaction
    public void pay(long id, UUID key, BigDecimal amount, String method, Integer version) {
        var order = orders.lock(id);
        if (samePayment(key, id, null, "PAYMENT", amount, method, "Uplata"))
            return;
        checkPaymentVersion(order, version);
        requireCurrentBill(order);
        Rules.require(Set.of("CASH", "CARD", "TRANSFER").contains(method), "Nepoznat način uplate.");
        var b = billingRepository.balance(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Obračun nije dostupan."));
        Rules.require(b.get("bill_id") != null, "Najpre zaključite obračun.");
        Rules.require(amount.signum() > 0 && amount.compareTo(decimal(b, "due")) <= 0,
                "Iznos mora biti pozitivan i ne veći od duga.");
        billingRepository.insertPayment(key, id, amount, method, Actor.name());
        orders.touch(id);
        audit.log("order", id, "PAYMENT", amount + " / " + method);
    }

    @JdbiTransaction
    public void reverse(long payment, UUID key, BigDecimal amount, String kind, String reason) {
        reverse(payment, key, amount, kind, reason, null);
    }

    @JdbiTransaction
    public void reverse(long payment, UUID key, BigDecimal amount, String kind, String reason, Integer version) {
        Actor.ownerOnly();
        var original = billingRepository.originalPayment(payment).orElseThrow(() -> new rs.radionica.error.BusinessException("Uplata nije pronađena."));
        long id = id(original, "order_id");
        var order = orders.lock(id);
        if (samePayment(key, id, payment, kind, amount, str(original, "method"), reason))
            return;
        checkPaymentVersion(order, version);
        Rules.require(Set.of("VOID", "REFUND").contains(kind), "Nepoznata korekcija.");
        Rules.text(reason, 1000);
        var already = decimal(billingRepository.reversedAmount(payment), "amount");
        Rules.require(
                amount.signum() > 0 && amount.compareTo(decimal(original, "amount").subtract(already)) <= 0,
                "Iznos premašuje raspoloživu originalnu uplatu.");
        if ("HANDED".equals(order.get("status"))
                && decimal(billingRepository.balance(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Obračun nije dostupan.")), "due").add(amount).signum() > 0) {
            Rules.require(order.get("customer_id") != null && Boolean.TRUE.equals(order.get("has_contact")),
                    "Za nastanak duga posle predaje potreban je kupac sa kontaktom. Najpre korigujte obračun.");
        }
        billingRepository.insertReversal(
                key, id, payment, kind, amount, (String) original.get("method"), reason, Actor.name());
        orders.touch(id);
        audit.log("order", id, kind, amount + " / " + reason);
    }

    private void checkPaymentVersion(Map<String, Object> order, Integer version) {
        Rules.require(version == null || id(order, "version") == version,
                "Stanje naloga je promenjeno. Osvežite nalog i proverite već evidentirane uplate i korekcije.");
    }

    private boolean samePayment(UUID key, long orderId, Long originalId, String kind, BigDecimal amount,
            String method, String reason) {
        var existing = billingRepository.findPaymentByKey(key);
        if (existing.isEmpty())
            return false;
        var saved = existing.getFirst();
        Rules.require(id(saved, "order_id") == orderId && Objects.equals(saved.get("original_id"), originalId)
                        && kind.equals(saved.get("kind")) && amount.compareTo(decimal(saved, "amount")) == 0
                        && method.equals(saved.get("method")) && reason.equals(saved.get("reason")),
                "Ovaj zahtev je već evidentiran sa drugim podacima. Osvežite nalog i proverite uplate.");
        return true;
    }

    private void requireCurrentBill(Map<String, Object> order) {
        Rules.require(!Boolean.TRUE.equals(order.get("bill_needs_revision")),
                "Po završetku dodatnog rada vlasnik treba da zaključi novi obračun.");
    }

    private Long verifiedIssue(long orderId) {
        // Lock in the same order as a movement: work order first, then physical set.
        billingRepository.lockPlannedSet(orderId);
        var planned = billingRepository.plannedIssue(orderId);
        if (planned.isEmpty())
            return null;
        var issue = planned.getFirst();
        Rules.require(issue.get("issue_movement_id") != null,
                "Pre predaje evidentirajte izdavanje kompleta " + issue.get("label") + " na ovom nalogu.");
        return id(issue, "issue_movement_id");
    }

    @JdbiTransaction
    public void hand(long id, int version, String recipient, String reason) {
        var order = orders.edit(id, version);
        Rules.require("READY".equals(order.get("status")), "Posao nije spreman.");
        orders.requireResolvedItems(id);
        requireCurrentBill(order);
        Long issued = verifiedIssue(id);
        var balance = billingRepository.balance(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Obračun nije dostupan."));
        Rules.require(balance.get("bill_id") != null, "Obračun nije zaključen.");
        if (decimal(balance, "due").signum() != 0) {
            Actor.ownerOnly();
            Rules.text(reason, 1000);
            Rules.require(order.get("customer_id") != null,
                    "Za otvorenu finansijsku obavezu potreban je identifikovan kupac.");
            if (!Boolean.TRUE.equals(order.get("has_contact"))) {
                int updated = billingRepository.fillCustomerContact(id);
                Rules.require(
                        updated == 1, "Za odloženu obavezu upišite telefon ili e-mail u karticu kupca.");
            }
        }
        String receivedBy = Rules.text(recipient, 200);
        billingRepository.handOver(issued, id);
        if (order.get("appointment_id") != null) {
            long appointment = id(order, "appointment_id");
            billingRepository.completeAppointment(appointment);
            audit.log("appointment", appointment, "COMPLETED", "Predaja na nalogu #" + id);
        }
        audit.log("order", id, "HANDED", receivedBy + " / " + reason);
    }

    public void requireOrderPayment(long paymentId, long orderId) {
        billingRepository.requireOrderPayment(paymentId, orderId).orElseThrow(() -> new rs.radionica.error.BusinessException("Uplata nije pronađena."));
    }
}
