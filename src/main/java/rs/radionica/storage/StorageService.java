package rs.radionica.storage;

import static rs.radionica.shared.Values.id;
import static rs.radionica.shared.Values.str;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.orders.OrderService;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.storage.repository.StorageRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.RequestData;
import rs.radionica.shared.Rules;
import rs.radionica.shared.WorkAccess;

@Service
public class StorageService {
    private final CustomerRepository customerRepository;
    private final StorageRepository storageRepository;
    private final Audit audit;
    private final WorkAccess workAccess;
    private final OrderService orders;
    private final ScheduleService schedule;

    public StorageService(
            StorageRepository storageRepository, Audit audit, OrderService orders,
            ScheduleService schedule, CustomerRepository customerRepository, WorkAccess workAccess) {
        this.workAccess = workAccess;
        this.customerRepository = customerRepository;
        this.storageRepository = storageRepository;
        this.audit = audit;
        this.orders = orders;
        this.schedule = schedule;
    }

    void lockStorage() {
        storageRepository.lockStorage();
    }

    @JdbiTransaction
    public long create(long customer, Long vehicle, String label, int quantity, String season, boolean rims,
            String details) {
        Rules.require(quantity > 0 && quantity <= 12, "Komplet mora imati 1–12 komada.");
        var c = customerRepository.activeCustomer(customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije dostupan."));
        Rules.require(
                !str(c, "phone").isBlank() || !str(c, "email").isBlank(), "Za čuvanje je potreban kontakt.");
        if (vehicle != null)
            customerRepository.requireCustomerVehicle(vehicle, customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Vozilo ne pripada kupcu."));
        long id = storageRepository.insertSet(
                customer, vehicle, Rules.text(label, 80), quantity, season, rims, Rules.text(details, 4000));
        audit.log("set", id, "CREATED", label);
        return id;
    }

    @JdbiTransaction
    public void archive(long set, int version, boolean active) {
        Actor.receptionOnly();
        schedule.lockSchedule();
        var row = storageRepository.lockSet(set).orElseThrow(() -> new rs.radionica.error.BusinessException("Komplet nije pronađen."));
        Rules.require(id(row, "version") == version, "Komplet je izmenjen. Osvežite stranicu.");
        Rules.require(!Objects.equals(row.get("active"), active), "Stanje kompleta je već promenjeno.");
        if (!active) {
            Rules.require("OUT".equals(row.get("state")),
                    "Komplet je na čuvanju. Najpre evidentirajte izdavanje.");
            Rules.require(storageRepository.countReservations(set) == 0,
                    "Komplet je rezervisan za aktivnu posetu. Najpre rešite termin ili nalog.");
        }
        storageRepository.setActive(active, set);
        audit.log("set", set, active ? "RESTORED" : "ARCHIVED", str(row, "label"));
    }

    private Map<String, Object> lockSet(long setId, Map<String, Object> order) {
        orders.requireAssigned(order);
        workAccess.requireSet(setId);
        var set = storageRepository.lockSet(setId).orElseThrow(() -> new rs.radionica.error.BusinessException("Komplet nije pronađen."));
        Rules.require(Boolean.TRUE.equals(set.get("active")),
                "Komplet je arhiviran. Najpre ga vratite u upotrebu.");
        Rules.require(order.get("customer_id") != null && id(order, "customer_id") == id(set, "customer_id"),
                "Komplet i nalog moraju imati istog kupca.");
        Rules.require(!Set.of("HANDED", "CANCELLED").contains(str(order, "status")), "Nalog je zatvoren.");
        return set;
    }

    private void free(long location, int quantity) {
        var l = storageRepository.lockLocation(location).orElseThrow(() -> new rs.radionica.error.BusinessException("Lokacija nije dostupna."));
        long occupied = storageRepository.occupiedQuantity(location);
        long available = id(l, "capacity") - occupied;
        Rules.require(available >= quantity,
                "Lokacija " + str(l, "name") + " ima " + Math.max(0, available) + " slobodnih mesta (zauzeto "
                        + occupied + " od " + id(l, "capacity") + "). Za ovu raspodelu potrebno je "
                        + quantity + " mesta.");
    }

    private boolean alreadyRecorded(UUID key, String submitted) {
        var saved = storageRepository.findMovementByKey(key);
        if (saved.isEmpty())
            return false;
        RequestData.requireMatch(submitted, saved.getFirst().get("request_input"));
        return true;
    }

    private void event(
            UUID key, String submitted, long set, long order, String kind, Long from, Long to, String note) {
        event(key, submitted, set, order, kind, from, to, note, locationSummary(set));
    }

    private String locationSummary(long set) {
        return storageRepository.locationSummary(set)
                .stream()
                .findFirst()
                .map(row -> str(row, "locations"))
                .orElse("");
    }

    private void event(UUID key, String submitted, long set, long order, String kind, Long from, Long to,
            String note, String locations) {
        var snapshot = storageRepository.movementSnapshot(set).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije pronađen."));
        String receipt = "Kupac: " + str(snapshot, "customer_name") + "\nRegistracija: " + str(snapshot, "registration")
                + "\nKomplet: " + str(snapshot, "label") + "\nKoličina: " + id(snapshot, "quantity") + " kom"
                + "\nVrsta: " + str(snapshot, "season") + (Boolean.TRUE.equals(snapshot.get("rims")) ? ", sa felnama" : ", bez felni")
                + "\nOpis: " + str(snapshot, "details") + "\nUgovoreni rok: " + str(snapshot, "due_date");
        storageRepository.insertMovement(key, submitted, set, order, kind, from, to, note, Actor.name(), receipt, locations);
        audit.log("set", set, kind, note);
        audit.log("order", order, "STORAGE_" + kind, str(snapshot, "label") + " / " + note);
        orders.touch(order);
    }
    public record Placement(long location, int quantity) {}

    static List<Placement> placements(long primary, int total, Map<Long, Integer> additional) {
        Rules.require(primary > 0 && total > 0 && additional.size() <= 11, "Proverite raspodelu kompleta.");
        var result = new TreeMap<Long, Integer>();
        int remaining = total;
        for (var entry : additional.entrySet()) {
            Rules.require(entry.getKey() > 0 && entry.getValue() > 0 && entry.getValue() < remaining
                            && entry.getKey() != primary,
                    "Proverite lokacije i broj guma. Na prvoj lokaciji mora ostati bar jedna guma.");
            remaining -= entry.getValue();
            result.put(entry.getKey(), entry.getValue());
        }
        Rules.require(remaining > 0, "Na prvoj lokaciji mora ostati bar jedna guma.");
        result.put(primary, remaining);
        return result.entrySet().stream().map(e -> new Placement(e.getKey(), e.getValue())).toList();
    }

    private void place(long set, List<Placement> placements) {
        for (var placement : placements) free(placement.location(), placement.quantity());
        for (var placement : placements)
            storageRepository.insertPlacement(set, placement.location(), placement.quantity());
    }

    @JdbiTransaction
    public void receive(long set, long order, long location, LocalDate due, BigDecimal price,
            String condition, UUID key) {
        receive(set, order, location, Map.of(), due, price, condition, key);
    }

    @JdbiTransaction
    public void receive(long set, long order, long location, Map<Long, Integer> additional, LocalDate due,
            BigDecimal price, String condition, UUID key) {
        lockStorage();
        String submitted = additional.isEmpty()
                ? RequestData.encode("RECEIVE", set, order, location, due, price, condition)
                : RequestData.encode("RECEIVE_SPLIT", set, order, location, new TreeMap<>(additional), due,
                          price, condition);
        if (!alreadyRecorded(key, submitted))
            receive(set, order, location, additional, due, price, condition, key, submitted);
    }

    private void receive(long set, long order, long location, Map<Long, Integer> additional, LocalDate due,
            BigDecimal price, String condition, UUID key, String submitted) {
        var workOrder = orders.lock(order);
        orders.requireMutableItems(workOrder);
        var s = lockSet(set, workOrder);
        Rules.require(str(s, "state").equals("OUT"), "Komplet je već na čuvanju.");
        Rules.require(!due.isBefore(LocalDate.now(rs.radionica.scheduling.ScheduleService.ZONE)),
                "Rok ne može biti u prošlosti.");
        var distribution = placements(location, ((Number) s.get("quantity")).intValue(), additional);
        Rules.text(condition, 2000);
        place(set, distribution);
        long item = storageRepository.insertStorageCharge(
                order, "Čuvanje " + str(s, "label") + " do " + due, price);
        storageRepository.insertPeriod(set, due, condition, price, order, item);
        storageRepository.markStored(location, set);
        event(key, submitted, set, order, "RECEIVE", null, location, condition);
    }

    @JdbiTransaction
    public void move(long set, long order, long location, String reason, UUID key) {
        move(set, order, location, Map.of(), reason, key);
    }

    @JdbiTransaction
    public void move(
            long set, long order, long location, Map<Long, Integer> additional, String reason, UUID key) {
        lockStorage();
        String submitted = additional.isEmpty()
                ? RequestData.encode("MOVE", set, order, location, reason)
                : RequestData.encode("MOVE_SPLIT", set, order, location, new TreeMap<>(additional), reason);
        if (alreadyRecorded(key, submitted))
            return;
        var s = lockSet(set, orders.lock(order));
        Rules.require(str(s, "state").equals("STORED"), "Komplet nije u skladištu.");
        var distribution = placements(location, ((Number) s.get("quantity")).intValue(), additional);
        String previous = locationSummary(set);
        storageRepository.clearPlacements(set);
        place(set, distribution);
        storageRepository.updatePrimaryLocation(location, set);
        event(key, submitted, set, order, "MOVE", (Long) s.get("location_id"), location,
                Rules.text(reason, 1000), previous + " → " + locationSummary(set));
    }

    @JdbiTransaction
    public void issue(long set, long order, String recipient, UUID key) {
        lockStorage();
        String submitted = RequestData.encode("ISSUE", set, order, recipient);
        if (!alreadyRecorded(key, submitted))
            issue(set, order, recipient, key, submitted);
    }

    private void issue(long set, long order, String recipient, UUID key, String submitted) {
        var s = lockSet(set, orders.lock(order));
        Rules.require(str(s, "state").equals("STORED"), "Komplet je već izdat.");
        var reservations = storageRepository.reservations(set);
        Rules.require(reservations.isEmpty()
                        || reservations.stream().anyMatch(r -> Objects.equals(r.get("order_id"), order)),
                "Komplet je rezervisan za drugu posetu.");
        String previous = locationSummary(set);
        storageRepository.clearPlacements(set);
        storageRepository.closeActivePeriod(set);
        storageRepository.markIssued(set);
        event(key, submitted, set, order, "ISSUE", (Long) s.get("location_id"), null,
                Rules.text(recipient, 1000), previous);
    }

    @JdbiTransaction
    public void exchange(long outgoing, long incoming, long order, long location, LocalDate due,
            BigDecimal price, String condition, String recipient, UUID key) {
        exchange(outgoing, incoming, order, location, Map.of(), due, price, condition, recipient, key);
    }

    @JdbiTransaction
    public void exchange(long outgoing, long incoming, long order, long location,
            Map<Long, Integer> additional, LocalDate due, BigDecimal price, String condition,
            String recipient, UUID key) {
        lockStorage();
        String submitted = additional.isEmpty()
                ? RequestData.encode(
                          "EXCHANGE", outgoing, incoming, order, location, due, price, condition, recipient)
                : RequestData.encode("EXCHANGE_SPLIT", outgoing, incoming, order, location,
                          new TreeMap<>(additional), due, price, condition, recipient);
        if (alreadyRecorded(key, submitted))
            return;
        Rules.require(outgoing != incoming, "Izaberite dva različita kompleta.");
        issue(outgoing, order, recipient, key, submitted);
        UUID incomingKey =
                UUID.nameUUIDFromBytes((key + ":incoming").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        receive(incoming, order, location, additional, due, price, condition, incomingKey,
                RequestData.encode("EXCHANGE_IN", key));
    }

    @JdbiTransaction
    public void renew(long set, long order, LocalDate due, BigDecimal price, String reason, UUID key) {
        lockStorage();
        String submitted = RequestData.encode("RENEW", set, order, due, price, reason);
        if (alreadyRecorded(key, submitted))
            return;
        var workOrder = orders.lock(order);
        orders.requireMutableItems(workOrder);
        var s = lockSet(set, workOrder);
        Rules.require(str(s, "state").equals("STORED"), "Komplet nije na čuvanju.");
        var p = storageRepository.activePeriod(set).orElseThrow(() -> new rs.radionica.error.BusinessException("Komplet nije na čuvanju."));
        Rules.require(due.isAfter(((java.sql.Date) p.get("due_date")).toLocalDate()),
                "Novi rok mora biti kasniji.");
        Rules.text(reason, 1000);
        storageRepository.closePeriod((Long) p.get("id"));
        long item = storageRepository.insertStorageCharge(
                order, "Produženje " + str(s, "label") + " do " + due, price);
        storageRepository.insertPeriod(set, due, reason, price, order, item);
        event(key, submitted, set, order, "RENEW", (Long) s.get("location_id"), (Long) s.get("location_id"),
                reason);
    }

    @JdbiTransaction
    public void detail(long set, int position, String brand, String dimension, String dot, BigDecimal tread,
            String damage) {
        workAccess.requireSet(set);
        var s = storageRepository.lockSet(set).orElseThrow(() -> new rs.radionica.error.BusinessException("Komplet nije pronađen."));
        Rules.require(
                Boolean.TRUE.equals(s.get("active")), "Komplet je arhiviran. Najpre ga vratite u upotrebu.");
        Rules.require(position > 0 && position <= id(s, "quantity"), "Neispravna pozicija.");
        Rules.require(tread == null || tread.signum() >= 0, "Neispravna dubina šare.");
        storageRepository.saveTyreDetail(set, position, brand, dimension, dot, tread, damage);
        audit.log("set", set, "DETAIL",
                position + " / " + brand + " / " + dimension + " / " + tread + " / " + damage);
    }

    public void verifyDistribution(long setId, String primaryQuantity, Map<Long, Integer> additional) {
        workAccess.requireSet(setId);
        long total = storageRepository.setQuantity(setId);
        long remaining = total - additional.values().stream().mapToLong(Integer::longValue).sum();
        Rules.require(Long.parseLong(primaryQuantity) == remaining && remaining > 0,
                "Broj guma na prvoj lokaciji i dodatnim lokacijama mora da odgovara broju guma u kompletu ("
                        + total + ").");
    }
}
