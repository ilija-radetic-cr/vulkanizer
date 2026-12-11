package rs.radionica.billing.web;

import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.billing.ReportQueryService;

@Controller
public class ReportPageController {
    private final ReportQueryService reportQueryService;

    public ReportPageController(ReportQueryService reportQueryService) {
        this.reportQueryService = reportQueryService;
    }

    @GetMapping("/reports")
    @PreAuthorize("hasRole('OWNER')")
    String reports(@RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to, Model model) {
        model.addAllAttributes(reportQueryService.reports(from, to));
        return "reports";
    }
}
