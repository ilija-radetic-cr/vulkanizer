package rs.radionica.orders;

import static rs.radionica.shared.Values.decimal;
import static rs.radionica.shared.Values.id;
import static rs.radionica.shared.Values.str;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import rs.radionica.portal.CustomerUser;
import rs.radionica.error.BusinessException;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.orders.repository.OrderRepository;
import rs.radionica.scheduling.repository.ScheduleRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.RequestData;
import rs.radionica.shared.Rules;

@Service
public class OrderService {
    private final ScheduleRepository scheduleRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final OrderRepository orderRepository;
    private final Audit audit;
    private final ScheduleService schedule;

    public OrderService(
            OrderRepository orderRepository, Audit audit, ScheduleService schedule,
            AccountRepository accountRepository, CustomerRepository customerRepository,
            ScheduleRepository scheduleRepository) {
        this.scheduleRepository = scheduleRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.orderRepository = orderRepository;
        this.audit = audit;
        this.schedule = schedule;
    }

    public Map<String, Object> lock(long id) {
        return orderRepository.lockOrder(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Nalog nije pronađen."));
    }

    public Map<String, Object> edit(long id, int version) {
        var o = lock(id);
        Rules.require(id(o, "version") == version, "Nalog je izmenjen. Osvežite prikaz i proverite podatke.");
        Rules.require(!Set.of("HANDED", "CANCELLED").contains(str(o, "status")), "Nalog je zatvoren.");
        return o;
    }

    public void touch(long id) {
        orderRepository.incrementVersion(id);
    }

    private boolean mechanicActor() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext()
                           .getAuthentication();
        return auth != null
                && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_MECHANIC"));
    }

    public void requireAssigned(Map<String, Object> order) {
        if (!mechanicActor())
            return;
        Rules.require(Boolean.TRUE.equals(order.get("dispatched")), "Prijem još priprema nalog.");
        Rules.require(order.get("mechanic_id") != null
                        && orderRepository.countAssignedAccount((Long) order.get("mechanic_id"), Actor.name())
                                == 1,
                "Ovaj posao mora biti dodeljen vama. Obratite se prijemu.");
    }

    @JdbiTransaction
    public void assign(long id, int version, long mechanic) {
        Actor.receptionOnly();
        schedule.lockSchedule();
        var order = edit(id, version);
        requireServiceVisit(order);
        Rules.require(Set.of("WAITING", "PAUSED").contains(str(order, "status")),
                "Dodela je moguća dok posao čeka ili je pauziran.");
        accountRepository.findMechanic(mechanic)
                .orElseThrow(() -> new rs.radionica.error.BusinessException("Korisnik nije pronađen."));
        orderRepository.assignMechanic(mechanic, id);
        audit.log("order", id, "ASSIGNED", "Majstor #" + mechanic);
    }

    private void requireServiceVisit(Map<String, Object> order) {
        Rules.require(
                !Boolean.TRUE.equals(order.get("storage_only")), "Skladišna poseta ne zahteva rad majstora.");
    }

    @JdbiTransaction
    public void dispatch(long id, int version) {
        Actor.receptionOnly();
        var order = edit(id, version);
        requireServiceVisit(order);
        Rules.require(
                "WAITING".equals(order.get("status")) && !Boolean.TRUE.equals(order.get("dispatched")),
                "Nalog nije u pripremi.");
        Rules.require(order.get("mechanic_id") != null, "Dodelite majstora.");
        requireAgreedWork(id);
        orderRepository.dispatch(id);
        audit.log("order", id, "DISPATCHED", "Prijem potvrdio dogovorene usluge");
    }

    private void requireAgreedWork(long id) {
        Rules.require(
                orderRepository.countAgreedItems(id) > 0, "Unesite dogovorenu uslugu pre predaje u rad.");
    }

    public void mutableBill(long orderId) {
        Rules.require(orderRepository.countCurrentBills(orderId) == 0,
                "Obračun je zaključen. Vlasnik može ponovo otvoriti rad.");
    }

    public void requireMutableItems(Map<String, Object> order) {
        Rules.require(!"READY".equals(order.get("status")), "Za izmenu stavki prvo vratite nalog u rad.");
        mutableBill(id(order, "id"));
    }

    // Call under the order row lock, shared by every operation that changes its items.
    public void requireResolvedItems(long orderId) {
        Rules.require(orderRepository.countUnresolvedItems(orderId) == 0,
                "Razrešite dodatne radove i označite izvršene stavke.");
    }

    @JdbiTransaction
    public long create(UUID key, Long customer, Long vehicle, String subject, String contact,
            Long appointment, Long related, Integer appointmentVersion) {
        return create(
                key, customer, vehicle, subject, contact, appointment, related, appointmentVersion, false);
    }

    @JdbiTransaction
    public long create(UUID key, Long customer, Long vehicle, String subject, String contact,
            Long appointment, Long related, Integer appointmentVersion, boolean storageOnly) {
        Rules.require(!storageOnly || (customer != null && appointment == null),
                "Za skladišnu posetu izaberite kupca.");
        String submitted = RequestData.encode(
                customer, vehicle, subject, contact, appointment, related, appointmentVersion);
        if (storageOnly)
            submitted = RequestData.encode("STORAGE", submitted);
        orderRepository.lockCreation();
        var previous = orderRepository.findByRequestKey(key);
        if (!previous.isEmpty()) {
            RequestData.requireMatch(submitted, previous.getFirst().get("request_input"));
            return id(previous.getFirst(), "id");
        }
        String note = "";
        Long assignedMechanic = null;
        if (appointment != null) {
            var visit = scheduleRepository.lockAppointment(appointment).orElseThrow(() -> new rs.radionica.error.BusinessException("Termin nije pronađen."));
            var existing = orderRepository.findByAppointment(appointment);
            if (!existing.isEmpty())
                return id(existing.getFirst(), "id");
            Rules.require("BOOKED".equals(visit.get("status")), "Termin nije aktivan.");
            Rules.require(appointmentVersion != null && id(visit, "version") == appointmentVersion,
                    "Termin je u međuvremenu promenjen.");
            note = str(visit, "note");
            customer = id(visit, "customer_id");
            vehicle = (Long) visit.get("vehicle_id");
            subject = str(visit, "description");
            assignedMechanic = id(visit, "mechanic_id");
            orderRepository.markArrived(appointment);
        }
        subject = Rules.text(subject, 250);
        boolean hasContact = !contact.isBlank();
        Rules.require(contact.length() <= 400, "Kontakt za posetu je predugačak.");
        if (customer != null) {
            var c = customerRepository.activeCustomer(customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije dostupan."));
            if (!hasContact) {
                hasContact = !str(c, "phone").isBlank() || !str(c, "email").isBlank();
                contact = java.util.stream.Stream.of(str(c, "name"), str(c, "phone"), str(c, "email"))
                                  .filter(value -> !value.isBlank())
                                  .collect(java.util.stream.Collectors.joining(" / "));
            }
        }
        if (vehicle != null) {
            var v = orderRepository.vehicle(vehicle).orElseThrow(() -> new rs.radionica.error.BusinessException("Vozilo nije pronađeno."));
            Rules.require(customer != null && id(v, "customer_id") == customer,
                    "Vozilo ne pripada izabranom kontaktu.");
            subject = str(v, "registration") + " · " + subject;
        }
        if (related != null)
            orderRepository.requireHandedOrder(related).orElseThrow(() -> new rs.radionica.error.BusinessException("Povezani nalog nije završen."));
        long id = orderRepository.insertOrder(key, submitted, customer, vehicle, subject, contact, hasContact,
                appointment, related, note, assignedMechanic, storageOnly);
        audit.log("order", id, "CREATED", subject);
        return id;
    }

    @JdbiTransaction
    public void add(long id, int version, long service, BigDecimal quantity, boolean extra) {
        var order = edit(id, version);
        requireServiceVisit(order);
        requireAssigned(order);
        requireMutableItems(order);
        if (mechanicActor())
            extra = true;
        var s = orderRepository.activeService(service).orElseThrow(() -> new rs.radionica.error.BusinessException("Usluga nije dostupna."));
        Rules.require(
                !Boolean.TRUE.equals(s.get("storage_tariff")), "Čuvanje se obračunava pri prijemu kompleta.");
        Rules.require(quantity.compareTo(new BigDecimal("999999.99")) <= 0,
                "Količina može biti najviše 999999,99.");
        Rules.line(quantity, decimal(s, "price"));
        orderRepository.insertItem(id, service, (String) s.get("name"), (String) s.get("unit"), quantity,
                (BigDecimal) s.get("price"), extra ? "PENDING" : "APPROVED");
        touch(id);
        audit.log("order", id, "ITEM_ADDED", s.get("name") + " x " + quantity);
    }

    @JdbiTransaction
    public void pack(long id, int version, long pack) {
        var order = edit(id, version);
        requireServiceVisit(order);
        requireMutableItems(order);
        var items = orderRepository.packageItems(id, pack);
        Rules.require(!items.isEmpty(), "Paket nema stavki.");
        for (var item : items) {
            Rules.require(!Boolean.TRUE.equals(item.get("storage_tariff")),
                    "Čuvanje evidentirajte pri prijemu kompleta, izvan paketa.");
            Rules.require(Boolean.TRUE.equals(item.get("active")),
                    "Paket sadrži neaktivnu uslugu: " + item.get("name"));
            Rules.require(!Boolean.TRUE.equals(item.get("present")),
                    "Nalog već sadrži uslugu iz paketa: " + item.get("name"));
        }
        for (var item : items) {
            orderRepository.insertPackageItem(id, (Long) item.get("service_id"), (String) item.get("name"),
                    (String) item.get("unit"), (BigDecimal) item.get("quantity"),
                    (BigDecimal) item.get("price"));
        }
        touch(id);
        audit.log("order", id, "PACKAGE", Long.toString(pack));
    }

    @JdbiTransaction
    public void item(long id, int version, long item, String action, String reason) {
        var order = edit(id, version);
        requireAssigned(order);
        requireMutableItems(order);
        var row = orderRepository.orderItem(item, id).orElseThrow(() -> new rs.radionica.error.BusinessException("Stavka naloga nije pronađena."));
        if (row.get("product_id") != null)
            Rules.require("remove".equals(action) && "APPROVED".equals(row.get("approval")) && !Boolean.TRUE.equals(row.get("done")),
                    "Za ovu stavku evidentirajte izdavanje ili vraćanje robe.");
        switch (action) {
            case "done" -> {
                Rules.require(str(order, "status").equals("WORKING"), "Najpre započnite posao.");
                Rules.require(str(row, "approval").equals("APPROVED"), "Rad nije odobren.");
                Rules.require(order.get("bay_id") != null || !orderRepository.itemRequiresBay(item),
                        "Za ovu uslugu potrebno je radno mesto. Pauzirajte posao i nastavite ga na mestu.");
                orderRepository.markItemDone(item);
            }
            case "approve", "reject" -> {
                Actor.receptionOnly();
                Rules.text(reason, 1000);
                Rules.require(!(boolean) row.get("done"), "Rad je već izvršen.");
                Rules.require("PENDING".equals(row.get("approval")), "Odluka je već zabeležena.");
                orderRepository.decideItem(action.equals("approve") ? "APPROVED" : "REJECTED", item);
            }
            case "remove" -> {
                Actor.receptionOnly();
                Rules.text(reason, 1000);
                Rules.require(!(boolean) row.get("done"), "Izvršena stavka se ne briše.");
                orderRepository.removeItem(item);
            }
            default -> throw new BusinessException("Nepoznata akcija.");
        }
        touch(id);
        audit.log("order", id, "ITEM_" + action, item + " / " + reason);
    }

    @JdbiTransaction
    public void customerDecision(long orderId, int version, long itemId, boolean approved) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomerUser customer))
            throw new AccessDeniedException("Prijavite se kao kupac.");
        var order = orderRepository.lockCustomerOrder(orderId, customer.customerId()).orElseThrow(() -> new rs.radionica.error.RecordNotFoundException("Zapis nije pronađen."));
        Rules.require(id(order, "version") == version, "Nalog je izmenjen. Osvežite prikaz i proverite podatke.");
        Rules.require(!Set.of("HANDED", "CANCELLED").contains(str(order, "status")), "Nalog je zatvoren.");
        requireMutableItems(order);
        var item = orderRepository.orderItem(itemId, orderId).orElseThrow(() -> new rs.radionica.error.BusinessException("Stavka naloga nije pronađena."));
        Rules.require(!(boolean) item.get("done") && "PENDING".equals(item.get("approval")),
                "Odluka je već zabeležena.");
        String action = approved ? "approve" : "reject";
        orderRepository.decideItem(approved ? "APPROVED" : "REJECTED", itemId);
        touch(orderId);
        audit.log("order", orderId, "ITEM_" + action, itemId + " / Odluka kupca putem portala");
    }

    @JdbiTransaction
    public void state(
            long id, int version, String next, Long bay, Long mechanic, boolean keepBay, String reason) {
        if ("WORKING".equals(next) || "CANCELLED".equals(next))
            schedule.lockSchedule();
        var order = edit(id, version);
        String old = str(order, "status");
        requireAssigned(order);
        switch (next) {
            case "WORKING" -> startWork(id, order, old, bay, mechanic, reason);
            case "WAITING" -> reopenCounterVisit(id, order, old, reason);
            case "PAUSED" -> pauseWork(id, old, keepBay, reason);
            case "READY" -> markReady(id, old);
            case "CANCELLED" -> cancelVisit(id, order, old, reason);
            default -> throw new BusinessException("Nedozvoljena promena statusa.");
        }
        if (!next.equals("WORKING"))
            orderRepository.endInterval(id);
        orderRepository.changeStatus(next, id);
        audit.log("order", id, old + " → " + next, reason);
    }

    private void startWork(long id, Map<String, Object> order, String old, Long bay, Long mechanic, String reason) {
        Rules.require(
                Set.of("WAITING", "PAUSED", "READY").contains(old), "Nalog se ne može pokrenuti.");
        requireServiceVisit(order);
        if ("WAITING".equals(old)) {
            Rules.require(Boolean.TRUE.equals(order.get("dispatched")),
                    "Prijem prvo mora da preda nalog majstoru.");
            requireAgreedWork(id);
        }
        if (old.equals("READY")) {
            Actor.receptionOnly();
            Rules.text(reason, 1000);
            if (orderRepository.countBills(id) > 0) {
                Actor.ownerOnly();
                orderRepository.markBillForRevision(id);
            }
        }
        Rules.require(mechanic != null, "Izaberite majstora.");
        Rules.require(bay != null || orderRepository.countServicesRequiringBay(id) == 0,
                "Za izabrane usluge potrebno je radno mesto.");
        if (mechanicActor())
            Rules.require(Objects.equals(order.get("mechanic_id"), mechanic),
                    "Preraspodelu majstora obavlja prijem.");
        if (bay != null)
            scheduleRepository.requireBay(bay).orElseThrow(() -> new rs.radionica.error.BusinessException("Radno mesto nije dostupno."));
        accountRepository.findMechanic(mechanic)
                .orElseThrow(() -> new rs.radionica.error.BusinessException("Korisnik nije pronađen."));
        Rules.require(orderRepository.countActiveBlocks(bay, mechanic) == 0,
                "Mesto ili majstor je trenutno blokiran.");
        Rules.require(orderRepository.countConflictingBookings(
                              (Long) order.get("appointment_id"), bay, mechanic)
                        == 0,
                "Mesto ili majstor su trenutno rezervisani za drugi termin. Prijem treba da "
                + "prilagodi raspored.");
        orderRepository.occupyBay(bay, mechanic, id);
        orderRepository.startInterval(id, mechanic);
    }

    private void reopenCounterVisit(long id, Map<String, Object> order, String old, String reason) {
        Actor.receptionOnly();
        Rules.require("READY".equals(old) && (Boolean.TRUE.equals(order.get("storage_only")) || orderRepository.goodsOnly(id)),
                "Poseta nije spremna za izmenu.");
        Rules.text(reason, 1000);
        if (orderRepository.countBills(id) > 0) {
            Actor.ownerOnly();
            orderRepository.markBillForRevision(id);
        }
    }

    private void pauseWork(long id, String old, boolean keepBay, String reason) {
        Rules.require(old.equals("WORKING"), "Samo posao u radu može da se pauzira.");
        Rules.text(reason, 1000);
        orderRepository.setBayOccupancy(keepBay, id);
    }

    private void markReady(long id, String old) {
        Rules.require(
                Set.of("WAITING", "WORKING", "PAUSED").contains(old), "Nalog se ne može završiti.");
        Rules.require(orderRepository.countWork(id) > 0,
                "Dodajte dogovorenu uslugu ili evidentirajte skladišnu radnju pre završetka.");
        requireResolvedItems(id);
        orderRepository.releaseBay(id);
    }

    private void cancelVisit(long id, Map<String, Object> order, String old, String reason) {
        Actor.receptionOnly();
        Rules.require(Set.of("WAITING", "WORKING", "PAUSED", "READY").contains(old),
                "Nalog nije otvoren za odustajanje.");
        Rules.text(reason, 1000);
        Rules.require(orderRepository.countCompletedItems(id) == 0
                        && orderRepository.countMovements(id) == 0
                        && orderRepository.countBills(id) == 0,
                "Nalog već ima izvršenu uslugu, skladišno kretanje ili obračun. Završite posetu kroz "
                + "obračun.");
        orderRepository.releaseBay(id);
        if (order.get("appointment_id") != null) {
            long appointment = id(order, "appointment_id");
            orderRepository.cancelAppointment(appointment);
            audit.log("appointment", appointment, "VISIT_CANCELLED", reason);
        }
    }

    @JdbiTransaction
    public void note(long id, int version, String note, int priority) {
        var order = edit(id, version);
        requireAssigned(order);
        if (mechanicActor())
            priority = ((Number) order.get("priority")).intValue();
        orderRepository.updateNote(Rules.text(note, 4000), priority, id);
        audit.log("order", id, "NOTE", note);
    }

    public boolean currentUserIsMechanic() {
        return orderRepository.countMechanic(Actor.name()) > 0;
    }
}
