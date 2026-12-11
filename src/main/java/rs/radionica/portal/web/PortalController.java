package rs.radionica.portal.web;

import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import java.util.UUID;
import java.time.LocalDate;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import rs.radionica.error.BusinessException;
import rs.radionica.scheduling.ScheduleService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import rs.radionica.portal.CustomerUser;
import rs.radionica.portal.PortalService;
import rs.radionica.portal.repository.PortalRepository;
import rs.radionica.orders.OrderService;

@Controller
public class PortalController {
    private final PortalRepository repository;
    private final PortalService portal;
    private final OrderService orders;
    public PortalController(PortalRepository repository, PortalService portal, OrderService orders) {
        this.repository = repository;
        this.portal = portal;
        this.orders = orders;
    }

    @GetMapping("/portal")
    String home(@AuthenticationPrincipal CustomerUser customer, @RequestParam(required=false) Long service,
            @RequestParam(defaultValue="1") int quantity, @RequestParam(required=false) LocalDate from,
            @RequestParam(required=false) Long vehicle, @RequestParam(required=false) Long set, Model model) {
        var form = new BookingRequestForm(service, quantity, from, vehicle, set, null, null, "", null);
        return showBooking(customer, form, model);
    }

    private String showBooking(CustomerUser customer, BookingRequestForm form, Model model) {
        populateHome(customer, model);
        var today = LocalDate.now(ScheduleService.ZONE);
        var from = form.from() == null || form.from().isBefore(today) ? today : form.from();
        model.addAttribute("booking", form);
        model.addAttribute("from", from);
        model.addAttribute("today", today);
        model.addAttribute("services", portal.services());
        model.addAttribute("bookingKey", UUID.randomUUID());
        if (form.service() != null && form.quantity() != null) {
            try {
                model.addAttribute("offer", portal.availability(customer.customerId(), form.service(),
                        form.quantity(), from, form.vehicle(), form.set()));
            } catch (BusinessException unavailable) {
                if (!model.containsAttribute("bookingError"))
                    model.addAttribute("bookingError", unavailable.getMessage());
            }
        }
        return "portal";
    }

    private void populateHome(CustomerUser customer, Model model) {
        long id = customer.customerId();
        model.addAttribute("vehicles", repository.vehicles(id));
        model.addAttribute("sets", repository.sets(id));
        model.addAttribute("appointments", repository.appointments(id));
        model.addAttribute("orders", repository.orders(id));
        model.addAttribute("requests", repository.requests(id));
    }

    @GetMapping("/portal/orders/{id}")
    String order(@AuthenticationPrincipal CustomerUser customer, @PathVariable long id, Model model) {
        model.addAttribute("order", portal.order(customer.customerId(), id));
        var items = repository.orderItems(customer.customerId(), id);
        model.addAttribute("items", items);
        model.addAttribute("agreedTotal", rs.radionica.shared.Rules.itemTotal(items));
        model.addAttribute("balance", portal.orderBalance(customer.customerId(), id));
        var pending = repository.pendingItems(customer.customerId(), id);
        model.addAttribute("pendingItems", pending);
        model.addAttribute("proposedTotal", rs.radionica.shared.Rules.itemTotal(pending));
        return "portal-order";
    }

    @PostMapping("/portal/orders/{id}/decision")
    String decision(@PathVariable long id, @RequestParam int version, @RequestParam long item,
            @RequestParam boolean approved) {
        orders.customerDecision(id, version, item, approved);
        return "redirect:/portal/orders/" + id;
    }

    @PostMapping({"/portal/appointments", "/portal/requests"})
    String book(@AuthenticationPrincipal CustomerUser customer, @Valid @ModelAttribute BookingRequestForm form,
            BindingResult result, Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("bookingError", result.getAllErrors().getFirst().getDefaultMessage());
            return showBooking(customer, form, model);
        }
        try {
            portal.book(form.requestKey(), customer.customerId(), form.service(), form.quantity(),
                    form.vehicle(), form.set(), form.start(), form.minutes(), form.note());
        } catch (BusinessException unavailable) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            model.addAttribute("bookingError", unavailable.getMessage());
            return showBooking(customer, form, model);
        }
        redirect.addFlashAttribute("bookingNotice", "Rezervacija je evidentirana. Detalji su u vašim terminima.");
        return "redirect:/portal";
    }

    @PostMapping("/portal/appointments/{id}/cancel")
    String cancelBooking(@AuthenticationPrincipal CustomerUser customer, @PathVariable long id,
            @RequestParam int version, RedirectAttributes redirect) {
        portal.cancelBooking(customer.customerId(), id, version);
        redirect.addFlashAttribute("bookingNotice", "Termin je otkazan.");
        return "redirect:/portal";
    }

    @PostMapping("/portal/requests/{id}/cancel")
    String cancelRequest(@AuthenticationPrincipal CustomerUser customer, @PathVariable long id) {
        portal.cancelRequest(customer.customerId(), id);
        return "redirect:/portal";
    }
}
