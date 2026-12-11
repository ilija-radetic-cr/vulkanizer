package rs.radionica.web;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import rs.radionica.shared.Actor;

@ControllerAdvice(
        assignableTypes = {rs.radionica.dashboard.DashboardController.class, rs.radionica.orders.web.OrderPageController.class, rs.radionica.orders.web.OrderActionController.class, rs.radionica.customers.web.CustomerPageController.class, rs.radionica.customers.web.CustomerActionController.class,
                rs.radionica.stock.StockController.class, rs.radionica.scheduling.web.CalendarPageController.class, rs.radionica.storage.web.StoragePageController.class, rs.radionica.admin.web.AdministrationPageController.class,
                rs.radionica.billing.web.ReportPageController.class, rs.radionica.billing.web.BillingActionController.class, rs.radionica.printing.PrintController.class, rs.radionica.portal.web.PortalAdministrationController.class})
public class PageAttributes {
    @ModelAttribute
    public void common(Model model) {
        model.addAttribute("user", Actor.name());
        model.addAttribute("owner", Actor.owner());
        model.addAttribute("reception", Actor.reception());
    }
}
