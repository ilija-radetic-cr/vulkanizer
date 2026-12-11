package rs.radionica.portal;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.error.BusinessException;
import rs.radionica.scheduling.BookingDetails;
import rs.radionica.shared.RequestData;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.portal.repository.PortalRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.Rules;
import static rs.radionica.shared.Values.id;

@Service
public class PortalService {
    private final PortalRepository repository;
    private final CustomerRepository customers;
    private final PasswordEncoder encoder;
    private final ScheduleService schedule;
    private final Audit audit;
    private final AccountRepository accounts;
    private final CatalogRepository catalog;

    public PortalService(PortalRepository repository, CustomerRepository customers, PasswordEncoder encoder,
            ScheduleService schedule, Audit audit, AccountRepository accounts, CatalogRepository catalog) {
        this.catalog = catalog;
        this.repository = repository;
        this.customers = customers;
        this.encoder = encoder;
        this.schedule = schedule;
        this.audit = audit;
        this.accounts = accounts;
    }

    @JdbiTransaction
    public void provision(long customer, String username, String password) {
        Actor.receptionOnly();
        customers.requireActiveCustomer(customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije dostupan."));
        String login = Rules.text(username, 74);
        Rules.require(login.matches("[A-Za-z0-9._-]+"), "Korisničko ime može sadržati slova, brojeve, tačku, crtu i donju crtu.");
        Rules.require(password.length() >= 12, "Lozinka mora imati najmanje 12 znakova.");
        Rules.require(accounts.countByUsername("kupac:" + login) == 0, "Korisničko ime je zauzeto.");
        repository.saveAccount(customer, "kupac:" + login, encoder.encode(password));
        audit.log("customer", customer, "PORTAL_ACCOUNT", "Pristup portalu podešen");
    }

    @JdbiTransaction
    public void disable(long customer) {
        Actor.receptionOnly();
        Rules.require(repository.disableAccount(customer) == 1, "Aktivan pristup portalu nije pronađen.");
        audit.log("customer", customer, "PORTAL_DISABLED", "Pristup portalu isključen");
    }

    public Map<String, Object> order(long customer, long id) {
        return repository.order(customer, id).orElseThrow(() -> new rs.radionica.error.RecordNotFoundException("Zapis nije pronađen."));
    }

    public Map<String, Object> orderBalance(long customer, long id) {
        return repository.orderBalance(customer, id).orElseThrow(() -> new rs.radionica.error.RecordNotFoundException("Zapis nije pronađen."));
    }

    public List<Map<String, Object>> services() {
        return catalog.serviceOptions();
    }

    public record Availability(String description, int minutes, Map<LocalDate, List<LocalDateTime>> days) {}

    private record Visit(String description, int minutes, boolean bayRequired) {}

    private Visit visit(long serviceId, int quantity) {
        Rules.require(quantity > 0 && quantity <= 480, "Količina mora biti između 1 i 480.");
        var service = catalog.service(serviceId).orElseThrow(() -> new BusinessException("Usluga nije dostupna."));
        Rules.require(quantity == 1 || Boolean.TRUE.equals(service.get("per_unit")),
                "Za ovu uslugu zakazuje se jedna poseta po terminu.");
        return new Visit(service.get("name") + " · " + quantity + " " + service.get("unit"),
                BookingDetails.duration(service, BigDecimal.valueOf(quantity)), Boolean.TRUE.equals(service.get("bay_required")));
    }

    private Long bookingVehicle(long customer, Long vehicle, Long set) {
        if (set != null) {
            Long registeredVehicle = (Long) repository.bookableSet(customer, set).orElseThrow(() -> new BusinessException("Komplet više nije dostupan za zakazivanje.")).get("vehicle_id");
            Rules.require(vehicle == null || registeredVehicle == null || vehicle.equals(registeredVehicle),
                    "Izabrani komplet pripada drugom vozilu.");
            if (vehicle == null) vehicle = registeredVehicle;
        }
        if (vehicle != null)
            Rules.require(repository.ownedVehicle(customer, vehicle) == 1, "Vozilo nije dostupno.");
        return vehicle;
    }

    private static LocalDateTime startOf(Map<String, Object> slot) {
        return ((Timestamp) slot.get("starts_at")).toInstant().atZone(ScheduleService.ZONE).toLocalDateTime();
    }

    public Availability availability(long customer, long service, int quantity, LocalDate from, Long vehicle, Long set) {
        vehicle = bookingVehicle(customer, vehicle, set);
        var visit = visit(service, quantity);
        Rules.require(!from.isBefore(LocalDate.now(ScheduleService.ZONE)), "Izaberite današnji ili kasniji datum.");
        var days = schedule.customerSlots(from, 7, visit.minutes(), visit.bayRequired(), vehicle).stream()
                .map(PortalService::startOf)
                .collect(java.util.stream.Collectors.groupingBy(LocalDateTime::toLocalDate, LinkedHashMap::new,
                        java.util.stream.Collectors.toList()));
        return new Availability(visit.description(), visit.minutes(), days);
    }

    @JdbiTransaction
    public long book(UUID key, long customer, long service, int quantity, Long vehicle, Long set,
            LocalDateTime start, int displayedMinutes, String note) {
        schedule.lockSchedule();
        String input = RequestData.encode(service, quantity, vehicle, set, start, displayedMinutes, note);
        var existing = repository.bookingByKey(key).orElse(null);
        if (existing != null) {
            Rules.require(id(existing,"customer_id") == customer, "Osvežite ponudu termina.");
            RequestData.requireMatch(input, existing.get("portal_booking_input"));
            return id(existing,"id");
        }
        vehicle = bookingVehicle(customer, vehicle, set);
        var visit = visit(service, quantity);
        Rules.require(visit.minutes() == displayedMinutes, "Trajanje usluge je promenjeno. Izaberite termin iz nove ponude.");
        var slot = schedule.customerSlots(start.toLocalDate(), 1, visit.minutes(), visit.bayRequired(), vehicle)
                .stream().filter(row -> start.equals(startOf(row))).findFirst()
                .orElseThrow(() -> new BusinessException("Taj termin više nije slobodan. Izaberite drugi termin."));
        long appointment = schedule.bookWithOptionalBay(null, customer, vehicle, visit.description(), "Portal",
                start, visit.minutes(), (Long) slot.get("bay_id"), id(slot,"mechanic_id"), set, note, 0);
        repository.identifyBooking(appointment, key, input);
        return appointment;
    }

    @JdbiTransaction
    public void cancelBooking(long customer, long appointment, int version) {
        schedule.lockSchedule();
        repository.requireUpcomingPortalBooking(customer, appointment).orElseThrow(() -> new BusinessException("Termin više nije dostupan za otkazivanje."));
        schedule.cancel(appointment, version, "CANCELLED", "Kupac otkazao preko portala.");
    }

    @JdbiTransaction
    public void accept(long requestId, LocalDateTime start, int minutes, Long bay, long mechanic) {
        Actor.receptionOnly();
        Map<String, Object> request = repository.lockRequest(requestId).orElseThrow(() -> new BusinessException("Zahtev nije pronađen."));
        Rules.require("PENDING".equals(request.get("status")), "Zahtev je već obrađen.");
        long appointment = schedule.bookWithOptionalBay(null, id(request, "customer_id"), (Long) request.get("vehicle_id"),
                (String) request.get("description"), "Portal", start, minutes, bay, mechanic,
                (Long) request.get("set_id"), "Zahtev sa portala #" + requestId, 0);
        repository.accept(requestId, appointment);
        audit.log("customer", id(request, "customer_id"), "PORTAL_BOOKING_ACCEPTED", Long.toString(requestId));
    }

    @JdbiTransaction
    public void decline(long requestId, String note) {
        Actor.receptionOnly();
        Map<String, Object> request = repository.lockRequest(requestId).orElseThrow(() -> new BusinessException("Zahtev nije pronađen."));
        Rules.require("PENDING".equals(request.get("status")), "Zahtev je već obrađen.");
        repository.decline(requestId, Rules.text(note, 1000));
        audit.log("customer", id(request, "customer_id"), "PORTAL_BOOKING_DECLINED", Long.toString(requestId));
    }

    @JdbiTransaction
    public void cancelRequest(long customerId, long requestId) {
        Map<String, Object> request = repository.lockRequest(requestId).orElseThrow(() -> new BusinessException("Zahtev nije pronađen."));
        Rules.require(id(request, "customer_id") == customerId, "Zahtev nije pronađen.");
        Rules.require("PENDING".equals(request.get("status")), "Zahtev je već obrađen.");
        repository.cancel(requestId);
    }
}
