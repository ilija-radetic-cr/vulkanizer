package rs.radionica.stock;

import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.orders.OrderQueryService;
import rs.radionica.shared.Rules;

@Controller
public class StockController {
    private final StockRepository stock;
    private final StockService service;
    private final OrderQueryService orders;

    public StockController(StockRepository stock, StockService service, OrderQueryService orders) {
        this.stock = stock;
        this.service = service;
        this.orders = orders;
    }

    @GetMapping("/stock")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String stock(@RequestParam(defaultValue="") String q, @RequestParam(defaultValue="false") boolean low,
            @RequestParam(defaultValue="0") int page, @RequestParam(required=false) Long order,
            @RequestParam(required=false) Long product, Model model) {
        page = Math.max(page, 0);
        var rows = stock.search(q.trim(), low, 30L * page);
        model.addAttribute("products", rows.subList(0, Math.min(30, rows.size())));
        model.addAttribute("more", rows.size() > 30);
        model.addAttribute("q", q);
        model.addAttribute("low", low);
        model.addAttribute("page", page);
        if (order != null) {
            var visit = orders.orderDetails(order, true);
            Rules.require(!Boolean.TRUE.equals(visit.get("storage_only"))
                            && java.util.Set.of("WAITING","WORKING","PAUSED").contains(visit.get("status")),
                    "Za rezervaciju robe potreban je otvoren servisni ili prodajni nalog.");
            model.addAttribute("visit", visit);
        }
        if (product != null) {
            model.addAttribute("product", service.balance(product));
            model.addAttribute("history", stock.history(product));
            model.addAttribute("purchases", stock.purchases(product));
            model.addAttribute("reservations", stock.reservations(product));
        }
        return "stock";
    }

    @PostMapping("/stock/products")
    @PreAuthorize("hasRole('OWNER')")
    String create(@RequestParam String sku, @RequestParam String name, @RequestParam String price, @RequestParam int minimum) {
        return "redirect:/stock?product=" + service.create(sku, name, Rules.money(price), minimum);
    }

    @PostMapping("/stock/{product}/price")
    @PreAuthorize("hasRole('OWNER')")
    String price(@PathVariable long product, @RequestParam int version, @RequestParam String price, @RequestParam int minimum) {
        service.price(product, version, Rules.money(price), minimum);
        return "redirect:/stock?product=" + product;
    }

    @PostMapping("/stock/{product}/movement")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String movement(@PathVariable long product, @RequestParam UUID requestKey, @RequestParam String kind,
            @RequestParam int quantity, @RequestParam String reason, @RequestParam(required=false) Long purchase) {
        service.record(product, purchase, requestKey, kind, quantity, reason);
        return "redirect:/stock?product=" + product;
    }

    @PostMapping("/stock/{product}/purchases")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String purchase(@PathVariable long product, @RequestParam UUID requestKey, @RequestParam String supplier,
            @RequestParam String reference, @RequestParam java.time.LocalDate expected, @RequestParam int quantity) {
        service.purchase(product, requestKey, supplier, reference, expected, quantity);
        return "redirect:/stock?product=" + product;
    }

    @PostMapping("/stock/{product}/purchases/{purchase}/close")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String close(@PathVariable long product, @PathVariable long purchase, @RequestParam int remaining, @RequestParam String reason) {
        service.closePurchase(product,purchase,remaining,reason);
        return "redirect:/stock?product=" + product;
    }

    @PostMapping("/orders/{id}/stock/reserve")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String reserve(@PathVariable long id, @RequestParam int version, @RequestParam long product,
            @RequestParam int productVersion, @RequestParam int quantity) {
        service.reserve(id, version, product, productVersion, quantity);
        return "redirect:/orders/" + id;
    }

    @PostMapping("/orders/{id}/stock/issue")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION','MECHANIC')")
    String issue(@PathVariable long id, @RequestParam int version, @RequestParam long item) {
        service.issueOrReturn(id, version, item, false, "");
        return "redirect:/orders/" + id;
    }

    @PostMapping("/orders/{id}/stock/return")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String returnGoods(@PathVariable long id, @RequestParam int version, @RequestParam long item, @RequestParam String reason) {
        service.issueOrReturn(id, version, item, true, reason);
        return "redirect:/orders/" + id;
    }
}
