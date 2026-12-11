package rs.radionica.dashboard;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.scheduling.CalendarQueryService;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.Actor;

@Service
public class DashboardService {
    private final DashboardRepository dashboardRepository;
    private final CalendarQueryService calendarQueryService;

    public DashboardService(
            DashboardRepository dashboardRepository, CalendarQueryService calendarQueryService) {
        this.dashboardRepository = dashboardRepository;
        this.calendarQueryService = calendarQueryService;
    }

    private List<Map<String, Object>> myOrders() {
        if (Actor.reception())
            return List.of();
        return dashboardRepository.assignedOrders(Actor.name());
    }

    public Map<String, Object> dashboard() {
        Map<String, Object> model = new LinkedHashMap<>();
        if (Actor.owner())
            model.put("ownerRevisions", dashboardRepository.requiringRevision());
        model.put("myOrders", myOrders());
        if (Actor.reception()) {
            model.put("needsApproval", dashboardRepository.awaitingApproval());
            model.put("readyOrders", dashboardRepository.readyOrders(Actor.owner()));
            model.put("unassignedOrders", dashboardRepository.awaitingDispatch());
            model.put("shopFloor", dashboardRepository.shopFloor());
            model.put("storageVisits", dashboardRepository.storageVisits());
        }
        addTodaysAppointments(model);
        return model;
    }

    private void addTodaysAppointments(Map<String, Object> model) {
        var now = Instant.now();
        var today = LocalDate.ofInstant(now, ScheduleService.ZONE);
        var upcoming = new ArrayList<Map<String, Object>>();
        var late = new ArrayList<Map<String, Object>>();
        for (var appointment : calendarQueryService.appointments(today, today, false)) {
            if (!"BOOKED".equals(appointment.get("status"))) {
                continue;
            }
            var start = (Timestamp) appointment.get("starts_at");
            if (start.toInstant().isBefore(now)) {
                late.add(appointment);
            } else if (upcoming.size() < 3) {
                upcoming.add(appointment);
            }
        }
        model.put("appointments", upcoming);
        model.put("lateAppointments", late);
    }
}
