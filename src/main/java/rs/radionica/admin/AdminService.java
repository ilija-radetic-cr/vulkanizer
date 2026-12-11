package rs.radionica.admin;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.admin.repository.AdministrationRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.Rules;

@Service
public class AdminService {
    private final AdministrationRepository administrationRepository;
    private final Audit audit;
    private final PasswordEncoder encoder;
    private final ScheduleService schedule;

    public AdminService(AdministrationRepository administrationRepository, Audit audit,
            PasswordEncoder encoder, ScheduleService schedule) {
        this.administrationRepository = administrationRepository;
        this.audit = audit;
        this.encoder = encoder;
        this.schedule = schedule;
    }

    @JdbiTransaction
    public void user(Long id, String username, String name, String password, String role, boolean active) {
        Actor.ownerOnly();
        schedule.lockSchedule();
        Rules.require(Set.of("OWNER", "RECEPTION", "MECHANIC").contains(role), "Nepoznata uloga.");
        Rules.text(username, 80);
        Rules.require(!username.startsWith("kupac:"), "Prefiks kupac: je namenjen korisnicima portala.");
        Rules.text(name, 120);
        if (id == null) {
            Rules.require(password.length() >= 12, "Lozinka mora imati najmanje 12 znakova.");
            id = administrationRepository.createAccount(
                    username, name, encoder.encode(password), role, active);
        } else {
            var before = administrationRepository.lockAccount(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Korisnik nije pronađen."));
            if (before.get("role").equals("OWNER") && (!active || !role.equals("OWNER")))
                Rules.require(administrationRepository.countOtherActiveOwners(id) > 0,
                        "Mora ostati aktivan vlasnik.");
            if (!active || role.equals("RECEPTION")) {
                Rules.require(administrationRepository.countFutureBookings(id) == 0
                                && administrationRepository.countAssignedWork(id) == 0,
                        "Najpre preraspodelite termine i poslove.");
            }
            administrationRepository.updateAccount(username, name, role, active, id);
            if (!password.isBlank()) {
                Rules.require(password.length() >= 12, "Lozinka mora imati najmanje 12 znakova.");
                administrationRepository.updatePassword(encoder.encode(password), id);
            }
        }
        audit.log("user", id, "SAVED", username + " / " + role + " / " + active);
    }

    @JdbiTransaction
    public void service(Long id, String name, String unit, BigDecimal price, int minutes, boolean perUnit,
            boolean bayRequired, boolean active) {
        Actor.ownerOnly();
        schedule.lockSchedule();
        Rules.text(name, 150);
        Rules.text(unit, 30);
        Rules.require(minutes > 0 && minutes <= 480 && price.signum() >= 0, "Neispravna cena ili trajanje.");
        if (id == null)
            id = administrationRepository.createService(
                    name, unit, price, minutes, perUnit, bayRequired, active);
        else {
            int updated = administrationRepository.updateService(
                    name, unit, price, minutes, perUnit, bayRequired, active, id);
            Rules.require(updated == 1, "Usluga nije pronađena.");
        }
        audit.log("service", id, "SAVED", name + " / " + price);
    }

    @JdbiTransaction
    public void resource(String type, String name, int capacity) {
        Actor.ownerOnly();
        Rules.text(name, 80);
        long id;
        if (type.equals("bay"))
            id = administrationRepository.createBay(name);
        else {
            Rules.require(capacity > 0, "Kapacitet mora biti pozitivan.");
            id = administrationRepository.createLocation(name, capacity);
        }
        audit.log(type, id, "CREATED", name);
    }

    @JdbiTransaction
    public void updateLocation(long id, String name, int capacity, boolean active) {
        Actor.ownerOnly();
        String normalizedName = Rules.text(name, 80);
        Rules.require(capacity > 0, "Kapacitet mora biti pozitivan.");
        administrationRepository.lockLocation(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Lokacija nije pronađena."));
        long occupied = administrationRepository.locationOccupancy(id);
        Rules.require(capacity >= occupied, "Kapacitet ne može biti manji od broja smeštenih guma.");
        Rules.require(active || occupied == 0, "Ispraznite lokaciju pre deaktiviranja.");
        administrationRepository.updateLocation(id, normalizedName, capacity, active);
        audit.log("location", id, "UPDATED", normalizedName + " / " + capacity + " / " + active);
    }

    @JdbiTransaction
    public void hours(int weekday, LocalTime opens, LocalTime closes, boolean active) {
        Actor.ownerOnly();
        schedule.lockSchedule();
        Rules.require(opens.isBefore(closes), "Kraj mora biti posle početka.");
        Rules.require(administrationRepository.countBookingsOutsideHours(weekday, active, opens, closes) == 0,
                "Novo radno vreme je u konfliktu sa terminima.");
        administrationRepository.updateHours(opens, closes, active, weekday);
        audit.log("hours", weekday, "UPDATED", opens + "–" + closes + " / " + active);
    }

    @JdbiTransaction
    public void packageItem(String name, Long pack, long service, BigDecimal quantity) {
        Actor.ownerOnly();
        Rules.require(quantity.signum() > 0, "Neispravna količina.");
        Rules.require(administrationRepository.countStorageTariffs(service) == 0,
                "Čuvanje se obračunava pri prijemu kompleta.");
        if (pack == null)
            pack = administrationRepository.createPackage(Rules.text(name, 150));
        administrationRepository.savePackageItem(pack, service, quantity);
        audit.log("package", pack, "ITEM", service + " / " + quantity);
    }

    @JdbiTransaction
    public void unblock(long id) {
        Actor.ownerOnly();
        administrationRepository.deleteBlock(id);
        audit.log("block", id, "REMOVED", "");
    }
}
