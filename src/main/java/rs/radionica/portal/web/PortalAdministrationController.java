package rs.radionica.portal.web;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.portal.PortalService;
import rs.radionica.portal.repository.PortalRepository;
import rs.radionica.shared.FormChoices;

@Controller
@PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
public class PortalAdministrationController {
    private final PortalService portal;
    private final PortalRepository repository;
    private final FormChoices choices;
    public PortalAdministrationController(PortalService portal, PortalRepository repository, FormChoices choices) {
        this.portal = portal;
        this.repository = repository;
        this.choices = choices;
    }

    @PostMapping("/customers/portal-account")
    String provision(@Valid @ModelAttribute PortalAdminForms.Account form) {
        portal.provision(form.customer(), form.username(), form.password());
        return "redirect:/customers/" + form.customer();
    }

    @PostMapping("/customers/portal-account/disable")
    String disable(@RequestParam long customer) {
        portal.disable(customer);
        return "redirect:/customers/" + customer;
    }

    @GetMapping("/portal-requests")
    String requests(Model model) {
        model.addAttribute("requests", repository.pendingRequests());
        java.util.Map<String, Object> attributes = new java.util.LinkedHashMap<>();
        choices.populate(attributes);
        model.addAllAttributes(attributes);
        return "portal-requests";
    }

    @PostMapping("/portal-requests/accept")
    String accept(@Valid @ModelAttribute PortalAdminForms.Accept form) {
        portal.accept(form.id(), form.start(), form.minutes(), form.bay(), form.mechanic());
        return "redirect:/portal-requests";
    }

    @PostMapping("/portal-requests/decline")
    String decline(@Valid @ModelAttribute PortalAdminForms.Decline form) {
        portal.decline(form.id(), form.note());
        return "redirect:/portal-requests";
    }
}
