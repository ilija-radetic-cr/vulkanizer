package rs.radionica.scheduling;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.scheduling.repository.ScheduleViewRepository;
import rs.radionica.storage.repository.SeasonalRepository;
import rs.radionica.shared.Actor;
import rs.radionica.shared.FormChoices;
import rs.radionica.shared.Rules;

@Service
public class CalendarQueryService {
    private final SeasonalRepository seasonalRepository;
    private final CatalogRepository catalogRepository;
    private final ScheduleViewRepository scheduleViewRepository;
    private final ScheduleService scheduleService;
    private final FormChoices formChoices;

    public CalendarQueryService(SeasonalRepository seasonalRepository, CatalogRepository catalogRepository,
            ScheduleViewRepository scheduleViewRepository, ScheduleService scheduleService,
            FormChoices formChoices) {
        this.seasonalRepository = seasonalRepository;
        this.catalogRepository = catalogRepository;
        this.scheduleViewRepository = scheduleViewRepository;
        this.scheduleService = scheduleService;
        this.formChoices = formChoices;
    }

    public List<Map<String, Object>> appointments(LocalDate from, LocalDate to, boolean upcoming) {
        return scheduleViewRepository.appointments(from, to, upcoming, Actor.reception() ? null : Actor.name());
    }

    public Map<String, Object> schedule(LocalDate date) {
        Map<String, Object> model = new LinkedHashMap<>();

        if (date == null)
            date = LocalDate.now(ScheduleService.ZONE);
        model.put("date", date);
        model.put("appointments", appointments(date, date.plusDays(6), false));
        model.put("blocks", scheduleViewRepository.resourceBlocks());
        if (Actor.owner())
            formChoices.populate(model);
        return model;
    }

    public Map<String, Object> booking(
            Long edit, Long period, Long service, Integer minutes, java.math.BigDecimal quantity, LocalDate date) {
        Map<String, Object> model = new LinkedHashMap<>();
        formChoices.populate(model);
        Rules.require(edit == null || period == null, "Izaberite vrstu zakazivanja.");
        var existing = edit == null ? null : scheduleViewRepository.booking(edit).orElseThrow(() -> new rs.radionica.error.BusinessException("Termin nije pronađen."));
        var source = period == null ? null : seasonalRepository.callCandidate(period).orElseThrow(() -> new rs.radionica.error.BusinessException("Poziv za čuvanje nije pronađen."));
        var selected = service == null ? null : catalogRepository.service(service).orElseThrow(() -> new rs.radionica.error.BusinessException("Usluga nije dostupna."));
        if (date == null)
            date = LocalDate.now(ScheduleService.ZONE);
        if (quantity == null)
            quantity = java.math.BigDecimal.ONE;
        Rules.require(quantity.signum() > 0 && quantity.compareTo(new java.math.BigDecimal("480")) <= 0,
                "Količina mora biti između 0 i 480.");
        if (minutes == null)
            minutes = selected != null ? BookingDetails.duration(selected, quantity)
                    : existing != null ? (Integer) existing.get("minutes") : 30;
        boolean bayRequired = selected != null ? Boolean.TRUE.equals(selected.get("bay_required"))
                : existing == null || existing.get("bay_id") != null;
        model.put("slots", scheduleService.slots(date, minutes, edit, bayRequired));
        model.put("bayRequired", bayRequired);
        model.put("date", date);
        model.put("minutes", minutes);
        model.put("edit", existing);
        model.put("source", source);
        model.put("selectedService", service);
        model.put("quantity", quantity);
        model.put("services", catalogRepository.serviceOptions());
        model.put("description",
                selected != null           ? selected.get("name")
                        : existing != null ? existing.get("description")
                        : source != null   ? "Sezonska zamena"
                                           : "");
        model.put("sets", scheduleViewRepository.availableSets(edit));
        return model;
    }
}
