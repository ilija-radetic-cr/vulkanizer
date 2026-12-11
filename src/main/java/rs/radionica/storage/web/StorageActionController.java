package rs.radionica.storage.web;

import static rs.radionica.web.FormInput.redirectToOrder;
import static rs.radionica.web.FormInput.requiredLong;
import static rs.radionica.web.FormInput.text;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.ModelAttribute;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.error.BusinessException;
import rs.radionica.orders.OrderService;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Rules;
import rs.radionica.storage.SeasonalService;
import rs.radionica.storage.StorageService;

@Controller
public class StorageActionController {
    private final OrderService orders;
    private final StorageService storage;
    private final SeasonalService seasonal;

    public StorageActionController(OrderService orders, StorageService storage, SeasonalService seasonal) {
        this.orders = orders;
        this.storage = storage;
        this.seasonal = seasonal;
    }

    @PostMapping("/storage/calls/{period}/stop")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String stopCalling(@PathVariable long period, @Valid @ModelAttribute StorageForms.StopCalling form) {
        seasonal.stopCalling(period, form.lastContact(), form.reason());
        return "redirect:/storage/calls";
    }

    @PostMapping("/storage/calls/{period}/resume")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String resumeCalling(@PathVariable long period, @RequestParam long set) {
        seasonal.resumeCalling(period);
        return "redirect:/storage/" + set;
    }

    @PostMapping("/storage/calls/{period}/callback")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String callback(@PathVariable long period, @Valid @ModelAttribute StorageForms.Callback form) {
        seasonal.callback(period, form.lastContact(), form.next(), form.note());
        return "redirect:/storage/calls";
    }

    @PostMapping("/storage/calls/{period}/renew")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String renew(@PathVariable long period, @Valid @ModelAttribute StorageForms.Renewal form) {
        return redirectToOrder(seasonal.renew(period, form.lastContact(), form.due(),
                Rules.money(form.price()), form.note(), form.requestKey()));
    }

    @PostMapping("/storage/create")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String set(@Valid @ModelAttribute StorageForms.SetForm form) {
        long id = storage.create(form.customer(), form.vehicle(), form.label(), form.quantity(), form.season(),
                form.rims(), form.details());
        return "redirect:/storage/" + id;
    }

    private static Map<Long, Integer> additionalLocations(Map<String, String> form) {
        Map<Long, Integer> result = new TreeMap<>();
        for (int i = 1; i <= 11; i++) {
            String location = text(form, "extraLocation" + i), quantity = text(form, "extraQuantity" + i);
            if (location.isEmpty() && quantity.isEmpty())
                continue;
            Rules.require(!location.isEmpty() && !quantity.isEmpty(),
                    "Za svaku dodatnu lokaciju unesite broj guma.");
            long locationId = Long.parseLong(location);
            int count = Integer.parseInt(quantity);
            Rules.require(result.putIfAbsent(locationId, count) == null, "Lokacija je izabrana više puta.");
        }
        return result;
    }

    private Map<Long, Integer> storageDistribution(Map<String, String> form) {
        Map<Long, Integer> additional = additionalLocations(form);
        String expected = text(form, "primaryQuantity");
        if (!expected.isEmpty()) {
            long set = "EXCHANGE".equals(text(form, "action")) ? requiredLong(form, "incoming")
                                                              : requiredLong(form, "set");
            storage.verifyDistribution(set, expected, additional);
        }
        return additional;
    }

    @PostMapping("/orders/{id}/storage")
    String movement(@PathVariable long id, @Valid @ModelAttribute MovementForm movement,
            @RequestParam Map<String, String> form) {
        if (Set.of("RECEIVE", "RENEW", "EXCHANGE").contains(movement.action()))
            Actor.receptionOnly();
        switch (movement.action()) {
            case "RECEIVE" ->
                storage.receive(movement.set(), id, movement.location(),
                        storageDistribution(form), movement.due(), Rules.money(movement.price()),
                        movement.note(), movement.requestKey());
            case "MOVE" ->
                storage.move(movement.set(), id, movement.location(), storageDistribution(form),
                        movement.note(), movement.requestKey());
            case "ISSUE" -> storage.issue(movement.set(), id, movement.note(), movement.requestKey());
            case "RENEW" ->
                storage.renew(movement.set(), id, movement.due(), Rules.money(movement.price()),
                        movement.note(), movement.requestKey());
            case "EXCHANGE" ->
                storage.exchange(movement.set(), movement.incoming(), id,
                        movement.location(), storageDistribution(form), movement.due(),
                        Rules.money(movement.price()), movement.note(), movement.recipient(), movement.requestKey());
            default -> throw new BusinessException("Nepoznata skladišna radnja.");
        }
        return redirectToOrder(id);
    }

    @PostMapping("/storage/{id}/archive")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String archiveSet(@PathVariable long id, @RequestParam int version, @RequestParam boolean active) {
        storage.archive(id, version, active);
        return "redirect:/storage/" + id;
    }

    @PostMapping("/storage/{id}/detail")
    String detail(@PathVariable long id, @Valid @ModelAttribute StorageForms.Detail form) {
        storage.detail(id, form.position(), form.brand(), form.dimension(), form.dot(),
                form.tread().isBlank() ? null : Rules.money(form.tread()), form.damage());
        return "redirect:/storage/" + id;
    }
}
