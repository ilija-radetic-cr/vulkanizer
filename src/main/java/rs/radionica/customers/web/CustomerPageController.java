package rs.radionica.customers.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.customers.CustomerQueryService;

@Controller
public class CustomerPageController {
    private final CustomerQueryService customerQueryService;

    public CustomerPageController(CustomerQueryService customerQueryService) {
        this.customerQueryService = customerQueryService;
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String customers(
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAllAttributes(customerQueryService.customers(q, page));
        model.addAttribute("customerForm", new CustomerForm(null, "", "", "", ""));
        return "customers";
    }

    @GetMapping("/customers/{id}")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String customer(@PathVariable long id, Model model) {
        model.addAllAttributes(customerQueryService.customer(id));
        var customer = (java.util.Map<?, ?>) model.getAttribute("c");
        model.addAttribute("customerForm", new CustomerForm(id, (String) customer.get("name"),
                (String) customer.get("phone"), (String) customer.get("email"), (String) customer.get("note")));
        model.addAttribute("vehicleForm", new VehicleForm(null, id, "", ""));
        return "customer";
    }
}
