package rs.radionica.billing.web;

import static rs.radionica.web.FormInput.redirectToOrder;

import jakarta.validation.Valid;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import rs.radionica.orders.OrderQueryService;
import rs.radionica.shared.Rules;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import rs.radionica.billing.BillingService;
import rs.radionica.orders.OrderService;

@Controller
public class BillingActionController {
    private final OrderService orders;
    private final BillingService billing;
    private final OrderQueryService queries;

    public BillingActionController(OrderService orders, BillingService billing, OrderQueryService queries) {
        this.orders = orders;
        this.billing = billing;
        this.queries = queries;
    }

    @PostMapping("/orders/{id}/bill")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String bill(@PathVariable long id, @Valid @ModelAttribute BillForm form) {
        billing.close(id, form.version(), Rules.money(form.discount()), form.reason(),
                form.correctedTotal().isBlank() ? null : Rules.money(form.correctedTotal()));
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/pay")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String pay(@PathVariable long id, @Valid @ModelAttribute("paymentForm") PaymentForm form,
            BindingResult result, Model model) {
        if (result.hasErrors()) {
            model.addAllAttributes(queries.order(id));
            return "order";
        }
        billing.pay(id, form.requestKey(), Rules.money(form.amount()), form.method(), form.version());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/reverse")
    @PreAuthorize("hasRole('OWNER')")
    String reverse(@PathVariable long id, @Valid @ModelAttribute ReversalForm form) {
        billing.requireOrderPayment(form.payment(), id);
        billing.reverse(form.payment(), form.requestKey(), Rules.money(form.amount()), form.kind(), form.reason(), form.version());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/hand")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String hand(@PathVariable long id, @Valid @ModelAttribute HandoverForm form) {
        billing.hand(id, form.version(), form.recipient(), form.reason());
        return redirectToOrder(id);
    }
}
