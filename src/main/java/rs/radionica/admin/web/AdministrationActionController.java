package rs.radionica.admin.web;


import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.ModelAttribute;
import rs.radionica.shared.Rules;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import rs.radionica.admin.AdminService;

@Controller
public class AdministrationActionController {
    private final AdminService admin;

    public AdministrationActionController(AdminService admin) {
        this.admin = admin;
    }

    @PostMapping("/catalog/save")
    @PreAuthorize("hasRole('OWNER')")
    String service(@Valid @ModelAttribute AdminForms.Service form) {
        admin.service(form.id(), form.name(), form.unit(), Rules.money(form.price()), form.minutes(),
                form.perUnit(), form.bayRequired(), form.active());
        return "redirect:/catalog";
    }

    @PostMapping("/catalog/package")
    @PreAuthorize("hasRole('OWNER')")
    String packageItem(@Valid @ModelAttribute AdminForms.PackageItem form) {
        admin.packageItem(form.name(), form.packageId(), form.service(), Rules.money(form.quantity()));
        return "redirect:/catalog";
    }

    @PostMapping("/settings/user")
    @PreAuthorize("hasRole('OWNER')")
    String user(@Valid @ModelAttribute AdminForms.User form) {
        admin.user(form.id(), form.username(), form.name(), form.password(), form.role(), form.active());
        return "redirect:/settings";
    }

    @PostMapping("/settings/resource")
    @PreAuthorize("hasRole('OWNER')")
    String resource(@Valid @ModelAttribute AdminForms.Resource form) {
        admin.resource(form.type(), form.name(), form.capacity());
        return "redirect:/settings";
    }

    @PostMapping("/settings/hours")
    @PreAuthorize("hasRole('OWNER')")
    String hours(@Valid @ModelAttribute AdminForms.Hours form) {
        admin.hours(form.weekday(), form.opens(), form.closes(), form.active());
        return "redirect:/settings";
    }

    @PostMapping("/settings/location")
    @PreAuthorize("hasRole('OWNER')")
    String updateLocation(@Valid @ModelAttribute AdminForms.Location form) {
        admin.updateLocation(form.id(), form.name(), form.capacity(), form.active());
        return "redirect:/settings";
    }
}
