package rs.radionica.admin.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import rs.radionica.admin.AdministrationQueryService;

@Controller
public class AdministrationPageController {
    private final AdministrationQueryService administrationQueryService;

    public AdministrationPageController(AdministrationQueryService administrationQueryService) {
        this.administrationQueryService = administrationQueryService;
    }

    @GetMapping("/catalog")
    String catalog(Model model) {
        model.addAllAttributes(administrationQueryService.catalog());
        return "catalog";
    }

    @GetMapping("/settings")
    @PreAuthorize("hasRole('OWNER')")
    String settings(Model model) {
        model.addAllAttributes(administrationQueryService.settings());
        return "settings";
    }
}
