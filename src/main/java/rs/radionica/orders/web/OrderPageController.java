package rs.radionica.orders.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.config.WorkshopUser;
import rs.radionica.orders.OrderQueryService;

@Controller
public class OrderPageController {
    private final OrderQueryService orderQueryService;

    public OrderPageController(OrderQueryService orderQueryService) {
        this.orderQueryService = orderQueryService;
    }

    @GetMapping("/orders")
    String orders(@RequestParam(defaultValue = "false") boolean open,
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAllAttributes(orderQueryService.orders(open, q, page));
        return "orders";
    }

    @GetMapping("/orders/new")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String newOrder(Model model, @AuthenticationPrincipal WorkshopUser user) {
        model.addAllAttributes(orderQueryService.newOrder(user.accountId()));
        model.addAttribute("orderForm", new OrderForm(java.util.UUID.randomUUID(), null, null, "", "",
                null, null, null, "SERVICE"));
        return "order-new";
    }

    @GetMapping("/orders/{id}")
    String order(@PathVariable long id, Model model) {
        model.addAllAttributes(orderQueryService.order(id));
        var order = (java.util.Map<?, ?>) model.getAttribute("o");
        var due = order.get("due") instanceof java.math.BigDecimal amount && amount.signum() > 0
                ? amount.toPlainString() : "";
        model.addAttribute("paymentForm", new rs.radionica.billing.web.PaymentForm(
                ((Number) order.get("version")).intValue(), java.util.UUID.randomUUID(), due, "CASH"));
        return "order";
    }
}
