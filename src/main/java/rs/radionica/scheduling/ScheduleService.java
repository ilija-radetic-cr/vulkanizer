package rs.radionica.scheduling;

import static rs.radionica.shared.Values.id;
import static rs.radionica.shared.Values.str;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.scheduling.repository.ScheduleRepository;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.Rules;

@Service
public class ScheduleService {
    public static final ZoneId ZONE = ZoneId.of("Europe/Belgrade");
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final ScheduleRepository scheduleRepository;
    private final Audit audit;

    public ScheduleService(
            ScheduleRepository scheduleRepository, Audit audit, AccountRepository accountRepository,
            CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.scheduleRepository = scheduleRepository;
        this.audit = audit;
    }

    public void lockSchedule() {
        scheduleRepository.lockSchedule();
    }

    public List<Map<String, Object>> slots(LocalDate date, int minutes, Long edit) {
        return slots(date, minutes, edit, true);
    }

    public List<Map<String, Object>> slots(LocalDate date, int minutes, Long edit, boolean bayRequired) {
        Rules.require(minutes > 0 && minutes <= 480, "Trajanje mora biti između 1 i 480 minuta.");
        return scheduleRepository.availableSlots(date, 7, minutes, edit, bayRequired, null, 3);
    }

    public List<Map<String, Object>> customerSlots(LocalDate date, int days, int minutes, boolean bayRequired, Long vehicle) {
        Rules.require(days >= 1 && days <= 7 && minutes > 0 && minutes <= 480, "Proverite period i trajanje termina.");
        return scheduleRepository.availableSlots(date, days, minutes, null, bayRequired, vehicle, null);
    }

    @JdbiTransaction
    public void prepare(long appointment, int version, int setVersion) {
        lockSchedule();
        var row = scheduleRepository.lockForPreparation(
                appointment, version, setVersion, Actor.reception(), Actor.name())
                .orElseThrow(() -> new rs.radionica.error.BusinessException("Termin ili komplet je promenjen ili više nije dostupan za pripremu."));
        int changed = scheduleRepository.markPrepared(Actor.name(), setVersion, (Long) row.get("id"));
        if (changed > 0)
            audit.log("appointment", appointment, "PREPARED", "Komplet pripremljen");
    }

    @JdbiTransaction
    public long book(Long id, long customer, Long vehicle, String description, String channel,
            LocalDateTime start, int minutes, long bay, long mechanic, Long setId, String note, int version) {
        return bookWithOptionalBay(id, customer, vehicle, description, channel, start, minutes, Long.valueOf(bay), mechanic,
                setId, note, version);
    }

    @JdbiTransaction
    public long bookWithOptionalBay(Long id, long customer, Long vehicle, String description, String channel,
            LocalDateTime start, int minutes, Long bay, long mechanic, Long setId, String note, int version) {
        lockSchedule();
        Rules.text(description, 250);
        Rules.require(minutes > 0 && minutes <= 480, "Trajanje mora biti između 1 i 480 minuta.");
        Rules.require(!start.atZone(ZONE).toInstant().isBefore(Instant.now()),
                "Termin mora početi u budućnosti. Za kupca koji je već stigao otvorite nalog bez termina.");
        var c = customerRepository.activeCustomer(customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije dostupan."));
        Rules.require(!str(c, "phone").isBlank() || !str(c, "email").isBlank(),
                "Za zakazivanje je potreban kontakt.");
        if (vehicle != null)
            customerRepository.requireCustomerVehicle(vehicle, customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Vozilo ne pripada kupcu."));
        if (setId != null) {
            // The issuing transaction takes this same row lock before releasing the set.
            var stored = scheduleRepository.lockStoredSet(setId, customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Komplet više nije dostupan za pripremu."));
            Rules.require(vehicle == null || stored.get("vehicle_id") == null || vehicle.equals(stored.get("vehicle_id")),
                    "Izabrani komplet je evidentiran za drugo vozilo kupca. Proverite registraciju i oznaku kompleta.");
            Rules.require(scheduleRepository.countOtherReservations(setId, id) == 0,
                    "Komplet je rezervisan za drugu posetu.");
        }
        if (bay != null)
            scheduleRepository.requireBay(bay).orElseThrow(() -> new rs.radionica.error.BusinessException("Radno mesto nije dostupno."));
        accountRepository.findMechanic(mechanic)
                .orElseThrow(() -> new rs.radionica.error.BusinessException("Korisnik nije pronađen."));
        var end = start.plusMinutes(minutes);
        var hours = scheduleRepository.openingHours(start.getDayOfWeek().getValue()).orElseThrow(() -> new rs.radionica.error.BusinessException("Radno vreme nije podešeno."));
        Rules.require(start.toLocalDate().equals(end.toLocalDate())
                        && !start.toLocalTime().isBefore(((java.sql.Time) hours.get("opens")).toLocalTime())
                        && !end.toLocalTime().isAfter(((java.sql.Time) hours.get("closes")).toLocalTime()),
                "Termin je van radnog vremena.");
        var from = start.atZone(ZONE).toOffsetDateTime();
        var to = end.atZone(ZONE).toOffsetDateTime();
        Rules.require(scheduleRepository.countOverlappingBlocks(bay, mechanic, to, from) == 0,
                "Resurs nije raspoloživ u tom periodu.");
        if (vehicle != null)
            Rules.require(!scheduleRepository.vehicleBusy(vehicle, id, from, to),
                    "Vozilo već ima termin u ovom periodu. Proverite postojeći termin u rasporedu.");
        var booking = new BookingDetails(
                customer, vehicle, description, channel, from, to, bay, mechanic, setId, note);
        if (id == null)
            id = scheduleRepository.insertBooking(booking);
        else {
            var old = scheduleRepository.lockAppointment(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Termin nije pronađen."));
            Rules.require(str(old, "status").equals("BOOKED"), "Možete pomerati samo zakazan termin.");
            Rules.require(id(old, "customer_id") == customer,
                    "Za drugog kupca otkažite postojeći i zakažite novi termin.");
            Rules.require(id(old, "version") == version, "Termin je u međuvremenu promenjen.");
            scheduleRepository.reschedule(booking, id);
            audit.log("appointment", id, "PREVIOUS", old.toString());
        }
        audit.log("appointment", id, "BOOKED", start + " / " + description);
        return id;
    }

    @JdbiTransaction
    public void cancel(long id, int version, String status, String reason) {
        lockSchedule();
        Rules.require(Set.of("CANCELLED", "NO_SHOW").contains(status), "Neispravan status.");
        var appointment = scheduleRepository.lockAppointment(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Termin nije pronađen."));
        Rules.require(id(appointment, "version") == version, "Termin je u međuvremenu promenjen.");
        Rules.require("BOOKED".equals(appointment.get("status")), "Termin više nije zakazan.");
        if ("NO_SHOW".equals(status)) {
            Rules.require(
                    ((java.sql.Timestamp) appointment.get("starts_at")).toInstant().isBefore(Instant.now()),
                    "Termin još nije počeo.");
        }
        scheduleRepository.cancel(status, id);
        audit.log("appointment", id, status, Rules.text(reason, 1000));
    }

    @JdbiTransaction
    public void block(Long bay, Long mechanic, LocalDateTime from, LocalDateTime to, String reason) {
        lockSchedule();
        Rules.require(bay != null || mechanic != null, "Izaberite resurs.");
        Rules.require(to.isAfter(from), "Kraj mora biti posle početka.");
        var start = from.atZone(ZONE).toOffsetDateTime();
        var end = to.atZone(ZONE).toOffsetDateTime();
        Rules.require(scheduleRepository.countOverlappingBookings(bay, mechanic, end, start) == 0,
                "Najpre pomerite termine koji su u konfliktu.");
        Rules.require(scheduleRepository.countOccupiedResources(start, end, bay, mechanic) == 0,
                "Najpre oslobodite mesto ili majstora koji je na poslu.");
        long id = scheduleRepository.insertBlock(bay, mechanic, start, end, Rules.text(reason, 1000));
        audit.log("block", id, "CREATED", reason);
    }
}
