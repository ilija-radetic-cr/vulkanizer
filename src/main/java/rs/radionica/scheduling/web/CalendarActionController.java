package rs.radionica.scheduling.web;


import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.ModelAttribute;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.admin.AdminService;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Rules;
import rs.radionica.storage.SeasonalService;
import rs.radionica.storage.StorageService;

@Controller
public class CalendarActionController {
    private final StorageService storage;
    private final ScheduleService schedule;
    private final AdminService admin;
    private final SeasonalService seasonal;

    public CalendarActionController(
            StorageService storage, ScheduleService schedule, AdminService admin, SeasonalService seasonal) {
        this.storage = storage;
        this.schedule = schedule;
        this.admin = admin;
        this.seasonal = seasonal;
    }

    @PostMapping("/schedule/save")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String book(@Valid @ModelAttribute BookingForm form) {
        LocalDateTime start;
        Long bay;
        long mechanic;
        if (form.slot().isEmpty()) {
            start = form.start();
            bay = form.bay();
            mechanic = form.mechanic();
        } else {
            String[] fields = form.slot().split("[|]", -1);
            Rules.require(fields.length == 3, "Izaberite važeći predlog termina.");
            start = LocalDateTime.parse(fields[0]);
            bay = fields[1].isBlank() ? null : Long.parseLong(fields[1]);
            mechanic = Long.parseLong(fields[2]);
        }
        Rules.require(!form.bayRequired() || bay != null, "Izaberite radno mesto.");
        if (form.period() != null)
            seasonal.book(form.period(), form.lastContact(), form.description(), start, form.minutes(), bay,
                    mechanic, form.note());
        else
            schedule.bookWithOptionalBay(form.id(), form.customer(), form.vehicle(), form.description(),
                    form.channel(), start, form.minutes(), bay, mechanic, form.set(), form.note(),
                    form.version() == null ? 0 : form.version());
        return "redirect:/schedule?date=" + start.toLocalDate();
    }

    @PostMapping("/storage/preparation/{id}")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION','MECHANIC')")
    String prepareSet(@PathVariable long id, @RequestParam int version, @RequestParam int setVersion,
            @RequestParam LocalDate date) {
        schedule.prepare(id, version, setVersion);
        return "redirect:/storage/preparation?date=" + date;
    }

    @PostMapping("/schedule/{id}/cancel")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String cancel(@PathVariable long id, @Valid @ModelAttribute CancelAppointmentForm form) {
        schedule.cancel(id, form.version(), form.status(), form.reason());
        return "redirect:/schedule";
    }

    @PostMapping("/schedule/block")
    @PreAuthorize("hasRole('OWNER')")
    String block(@Valid @ModelAttribute ResourceBlockForm form) {
        schedule.block(form.bay(), form.mechanic(), form.from(), form.to(), form.reason());
        return "redirect:/schedule";
    }

    @PostMapping("/schedule/unblock")
    @PreAuthorize("hasRole('OWNER')")
    String unblock(@RequestParam long id) {
        admin.unblock(id);
        return "redirect:/schedule";
    }
}
