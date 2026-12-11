package rs.radionica.orders.web;

import static rs.radionica.web.FormInput.redirectToOrder;

import jakarta.validation.Valid;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import rs.radionica.orders.OrderQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.config.WorkshopUser;
import rs.radionica.orders.DraftService;
import rs.radionica.orders.OrderService;

@Controller
public class OrderActionController {
    private final OrderService orders;
    private final DraftService drafts;
    private final OrderQueryService queries;

    public OrderActionController(OrderService orders, DraftService drafts, OrderQueryService queries) {
        this.orders = orders;
        this.drafts = drafts;
        this.queries = queries;
    }

    @PostMapping("/orders/create")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String create(@Valid @ModelAttribute("orderForm") OrderForm form, BindingResult result,
            @AuthenticationPrincipal WorkshopUser user, Model model) {
        if (result.hasErrors()) {
            model.addAllAttributes(queries.newOrder(user.accountId()));
            return "order-new";
        }
        long id = orders.create(form.requestKey(), form.customer(), form.vehicle(), form.subject(), form.contact(),
                form.appointment(), form.related(), form.version(), "STORAGE".equals(form.visitKind()));
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/items")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION','MECHANIC')")
    String add(@PathVariable long id, @Valid @ModelAttribute OrderForms.Add form) {
        boolean extra = form.extra() || orders.currentUserIsMechanic();
        orders.add(id, form.version(), form.service(), rs.radionica.shared.Rules.money(form.quantity()), extra);
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/package")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String pack(@PathVariable long id, @Valid @ModelAttribute OrderForms.PackageItem form) {
        orders.pack(id, form.version(), form.packageId());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/dispatch")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String dispatch(@PathVariable long id, @Valid @ModelAttribute OrderForms.Version form) {
        orders.dispatch(id, form.version());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/assign")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String assign(@PathVariable long id, @Valid @ModelAttribute OrderForms.Assignment form) {
        orders.assign(id, form.version(), form.mechanic());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/item")
    String item(@PathVariable long id, @Valid @ModelAttribute OrderForms.Item form) {
        orders.item(id, form.version(), form.item(), form.action(), form.reason());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/state")
    String state(@PathVariable long id, @Valid @ModelAttribute OrderForms.State form) {
        orders.state(id, form.version(), form.next(), form.bay(), form.mechanic(), form.keepBay(), form.reason());
        return redirectToOrder(id);
    }

    @PostMapping("/orders/{id}/note")
    String note(@PathVariable long id, @Valid @ModelAttribute OrderForms.Note form) {
        orders.note(id, form.version(), form.note(), form.priority());
        return redirectToOrder(id);
    }

    @PostMapping("/drafts/save")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String draft(@Valid @ModelAttribute OrderForms.Draft form, @AuthenticationPrincipal WorkshopUser user) {
        drafts.save(user.accountId(), user.getUsername(), form.body());
        return "redirect:/orders/new";
    }

    @PostMapping("/drafts/delete")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String deleteDraft(@RequestParam long id, @AuthenticationPrincipal WorkshopUser user) {
        drafts.delete(id, user.accountId());
        return "redirect:/orders/new";
    }
}
