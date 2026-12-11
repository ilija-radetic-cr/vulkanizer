package rs.radionica.storage;

import static rs.radionica.shared.Values.id;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.orders.OrderService;
import rs.radionica.storage.repository.SeasonalRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Rules;
import rs.radionica.shared.RequestData;
import rs.radionica.shared.Audit;

@Service
public class SeasonalService {
    private final SeasonalRepository seasonalRepository;
    private final OrderService orders;
    private final StorageService storage;
    private final ScheduleService schedule;
    private final Audit audit;

    public SeasonalService(SeasonalRepository seasonalRepository, OrderService orders, StorageService storage,
            ScheduleService schedule, Audit audit) {
        this.seasonalRepository = seasonalRepository;
        this.orders = orders;
        this.storage = storage;
        this.schedule = schedule;
        this.audit = audit;
    }

    private Map<String, Object> current(long period, long lastContact) {
        Actor.receptionOnly();
        schedule.lockSchedule();
        seasonalRepository.lockSetForPeriod(period).orElseThrow(() -> new rs.radionica.error.RecordNotFoundException("Zapis nije pronađen."));
        var row = seasonalRepository.callCandidate(period).orElseThrow(() -> new rs.radionica.error.BusinessException("Poziv za čuvanje nije pronađen."));
        Rules.require(id(row, "last_id") == lastContact,
                "Kontakt je u međuvremenu promenjen. Osvežite listu poziva.");
        return row;
    }

    @JdbiTransaction
    public void stopCalling(long period, long lastContact, String reason) {
        current(period, lastContact);
        String validatedReason = Rules.text(reason, 500);
        seasonalRepository.recordOptOut(period, Actor.name(), validatedReason);
        audit.log("storage_period", period, "CALLING_STOPPED", validatedReason);
    }

    @JdbiTransaction
    public void resumeCalling(long period) {
        Actor.receptionOnly();
        schedule.lockSchedule();
        seasonalRepository.lockSetForPeriod(period).orElseThrow(() -> new rs.radionica.error.RecordNotFoundException("Zapis nije pronađen."));
        Rules.require(seasonalRepository.removeOptOut(period) == 1, "Odluka da se ne poziva nije pronađena.");
        audit.log("storage_period", period, "CALLING_RESUMED", "Pozivanje ponovo uključeno");
    }

    @JdbiTransaction
    public void callback(long period, long lastContact, LocalDate next, String note) {
        current(period, lastContact);
        Rules.require(
                next.isAfter(LocalDate.now(ScheduleService.ZONE)), "Izaberite budući datum ponovnog poziva.");
        seasonalRepository.recordCallback(period, Actor.name(), next, Rules.text(note, 500));
    }

    @JdbiTransaction
    public long renew(long period, long lastContact, LocalDate due, BigDecimal price, String note, UUID key) {
        Actor.receptionOnly();
        // Follow storage's lock order before taking the set lock used by bookings.
        storage.lockStorage();
        var previous = seasonalRepository.renewalForRequest(key);
        if (!previous.isEmpty()) {
            var saved = previous.getFirst();
            Rules.require(id(saved, "period_id") == period, "Zahtev je već obrađen za drugi period.");
            long orderId = id(saved, "order_id");
            RequestData.requireMatch(RequestData.encode("RENEW", id(saved, "set_id"), orderId, due, price, note),
                    saved.get("request_input"));
            return orderId;
        }
        var row = current(period, lastContact);
        Rules.require(price.signum() >= 0 && !due.isBefore(LocalDate.now(ScheduleService.ZONE)),
                "Proverite ugovorenu cenu i rok.");
        long order = orders.create(key, id(row, "customer_id"), (Long) row.get("vehicle_id"),
                "Produženje čuvanja " + row.get("label"), "", null, null, null, true);
        storage.renew(id(row, "set_id"), order, due, price, note, key);
        seasonalRepository.recordRenewal(period, Actor.name(), order, note);
        return order;
    }

    @JdbiTransaction
    public long book(long period, long lastContact, String description, LocalDateTime start, int minutes,
            Long bay, long mechanic, String note) {
        var row = current(period, lastContact);
        long appointment = schedule.bookWithOptionalBay(null, id(row, "customer_id"), (Long) row.get("vehicle_id"),
                description, "Poziv", start, minutes, bay, mechanic, id(row, "set_id"), note, 0);
        seasonalRepository.recordBooking(period, Actor.name(), appointment, note);
        return appointment;
    }
}
