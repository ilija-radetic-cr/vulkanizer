package rs.radionica.customers.web;


import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import rs.radionica.customers.CustomerService;
import rs.radionica.customers.CustomerQueryService;

@Controller
public class CustomerActionController {
    private final CustomerService customers;
    private final CustomerQueryService queries;

    public CustomerActionController(CustomerService customers, CustomerQueryService queries) {
        this.customers = customers;
        this.queries = queries;
    }

    @PostMapping("/customers/save")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String customer(@Valid @ModelAttribute("customerForm") CustomerForm form, BindingResult result, Model model) {
        if (result.hasErrors()) {
            if (form.id() == null) {
                model.addAllAttributes(queries.customers("", 0));
                return "customers";
            }
            model.addAllAttributes(queries.customer(form.id()));
            model.addAttribute("vehicleForm", new VehicleForm(null, form.id(), "", ""));
            return "customer";
        }
        return "redirect:/customers/" + customers.save(form.id(), form.name(), form.phone(), form.email(), form.note());
    }

    @PostMapping("/vehicles/save")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String vehicle(@Valid @ModelAttribute("vehicleForm") VehicleForm form, BindingResult result, Model model) {
        if (result.hasErrors()) {
            if (form.customer() == null)
                throw new rs.radionica.error.BusinessException("Izaberite kupca.");
            model.addAllAttributes(queries.customer(form.customer()));
            var customer = (Map<?, ?>) model.getAttribute("c");
            model.addAttribute("customerForm", new CustomerForm(form.customer(), (String) customer.get("name"),
                    (String) customer.get("phone"), (String) customer.get("email"), (String) customer.get("note")));
            return "customer";
        }
        customers.vehicle(form.id(), form.customer(), form.registration(), form.description());
        return "redirect:/customers/" + form.customer();
    }
}
