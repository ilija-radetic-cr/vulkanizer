package rs.radionica.printing;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class PrintController {
    private final PrintQueryService printQueryService;

    public PrintController(PrintQueryService printQueryService) {
        this.printQueryService = printQueryService;
    }

    @GetMapping("/print/order/{id}")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String printOrder(@PathVariable long id, Model model) {
        model.addAllAttributes(printQueryService.printOrder(id));
        return "print";
    }

    @GetMapping("/print/bill/{id}")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String printBill(@PathVariable long id, Model model) {
        model.addAllAttributes(printQueryService.printBill(id));
        return "print";
    }

    @GetMapping("/print/movement/{id}")
    String printMovement(@PathVariable long id, Model model) {
        model.addAllAttributes(printQueryService.printMovement(id));
        return "print";
    }
}
