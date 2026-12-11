package rs.radionica.printing;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.error.BusinessException;
import rs.radionica.shared.WorkAccess;

@Service
public class PrintQueryService {
    private final PrintRepository printRepository;
    private final WorkAccess workAccess;

    public PrintQueryService(PrintRepository printRepository, WorkAccess workAccess) {
        this.workAccess = workAccess;
        this.printRepository = printRepository;
    }

    public Map<String, Object> printOrder(long id) {
        var order = printRepository.printableOrder(id)
                .orElseThrow(() -> new BusinessException("Nalog nije pronađen."));
        return Map.of("kind", "order", "title", "Radni nalog #" + id,
                "record", order, "lines", printRepository.printableItems(id));
    }

    public Map<String, Object> printBill(long id) {
        var bill = printRepository.printableBill(id)
                .orElseThrow(() -> new BusinessException("Obračun nije pronađen."));
        return Map.of("kind", "bill", "title", "Interni obračun #" + id + " — nije fiskalni račun",
                "record", bill, "lines", List.of());
    }

    public Map<String, Object> printMovement(long id) {
        var movement = printRepository.printableMovement(id)
                .orElseThrow(() -> new BusinessException("Kretanje kompleta nije pronađeno."));
        workAccess.requireOrder(((Number) movement.get("order_id")).longValue());
        return Map.of("kind", "movement", "title", "Potvrda o kretanju kompleta #" + id,
                "record", movement, "lines", List.of());
    }
}
