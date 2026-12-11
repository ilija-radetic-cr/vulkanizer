package rs.radionica.storage;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.scheduling.repository.ScheduleViewRepository;
import rs.radionica.storage.repository.SeasonalRepository;
import rs.radionica.storage.repository.StorageViewRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.FormChoices;
import rs.radionica.shared.Actor;
import rs.radionica.shared.WorkAccess;

@Service
public class StorageQueryService {
    private final SeasonalRepository seasonalRepository;
    private final CatalogRepository catalogRepository;
    private final ScheduleViewRepository scheduleViewRepository;
    private final StorageViewRepository storageViewRepository;
    private final FormChoices formChoices;
    private final WorkAccess workAccess;

    public StorageQueryService(SeasonalRepository seasonalRepository, CatalogRepository catalogRepository,
            ScheduleViewRepository scheduleViewRepository, StorageViewRepository storageViewRepository,
            FormChoices formChoices, WorkAccess workAccess) {
        this.workAccess = workAccess;
        this.seasonalRepository = seasonalRepository;
        this.catalogRepository = catalogRepository;
        this.scheduleViewRepository = scheduleViewRepository;
        this.storageViewRepository = storageViewRepository;
        this.formChoices = formChoices;
    }

    public Map<String, Object> calls() {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("calls", seasonalRepository.callsDue());
        model.put("tomorrow", LocalDate.now(ScheduleService.ZONE).plusDays(1));
        model.put("price",
                catalogRepository.storageTariff()
                        .stream()
                        .findFirst()
                        .map(row -> row.get("price"))
                        .orElse(null));
        return model;
    }

    public Map<String, Object> preparation(LocalDate date) {
        Map<String, Object> model = new LinkedHashMap<>();
        if (date == null)
            date = LocalDate.now(ScheduleService.ZONE).plusDays(1);
        model.put("date", date);
        model.put("preparations", scheduleViewRepository.preparation(date, Actor.reception() ? null : Actor.name()));
        return model;
    }

    public Map<String, Object> storage(String q, boolean archived, int page) {
        Map<String, Object> model = new LinkedHashMap<>();
        formChoices.populate(model);
        model.put("archived", archived);
        model.put("q", q);
        model.put("page", Math.max(0, page));
        model.put(
                "stored", storageViewRepository.searchSets(archived, "%" + q + "%", Math.max(0, page) * 30, Actor.reception() ? null : Actor.name()));
        return model;
    }

    public Map<String, Object> set(long id) {
        workAccess.requireSet(id);
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("s", storageViewRepository.setDetails(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Komplet nije pronađen.")));
        model.put("details", storageViewRepository.tyreDetails(id));
        model.put("periods", storageViewRepository.periods(id, Actor.reception() ? null : Actor.name()));
        model.put("movements", storageViewRepository.movements(id, Actor.reception() ? null : Actor.name()));
        return model;
    }
}
