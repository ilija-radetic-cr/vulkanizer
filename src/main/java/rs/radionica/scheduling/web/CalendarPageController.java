package rs.radionica.scheduling.web;

import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.scheduling.CalendarQueryService;
import rs.radionica.shared.Actor;

@Controller
public class CalendarPageController {
    private final CalendarQueryService calendarQueryService;

    public CalendarPageController(CalendarQueryService calendarQueryService) {
        this.calendarQueryService = calendarQueryService;
    }

    @GetMapping("/schedule")
    String schedule(@RequestParam(required = false) LocalDate date, @RequestParam(required = false) Long edit,
            Model model) {
        if (edit != null && Actor.reception())
            return "redirect:/schedule/booking?edit=" + edit;
        model.addAllAttributes(calendarQueryService.schedule(date));
        return "schedule";
    }

    @GetMapping("/schedule/booking")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String booking(@RequestParam(required = false) Long edit, @RequestParam(required = false) Long period,
            @RequestParam(required = false) Long service, @RequestParam(required = false) Integer minutes,
            @RequestParam(required = false) java.math.BigDecimal quantity,
            @RequestParam(required = false) LocalDate date, Model model) {
        model.addAllAttributes(calendarQueryService.booking(edit, period, service, minutes, quantity, date));
        return "booking";
    }
}
