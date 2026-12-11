package rs.radionica.admin;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.admin.repository.AdministrationRepository;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.shared.FormChoices;

@Service
public class AdministrationQueryService {
    private final AdministrationRepository administrationRepository;
    private final CatalogRepository catalogRepository;
    private final FormChoices formChoices;

    public AdministrationQueryService(AdministrationRepository administrationRepository,
            CatalogRepository catalogRepository, FormChoices formChoices) {
        this.administrationRepository = administrationRepository;
        this.catalogRepository = catalogRepository;
        this.formChoices = formChoices;
    }

    public Map<String, Object> catalog() {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("services", catalogRepository.catalog());
        model.put("packages", catalogRepository.packageContents());
        model.put("packOptions", catalogRepository.packageOptions());
        return model;
    }

    public Map<String, Object> settings() {
        Map<String, Object> model = new LinkedHashMap<>();
        formChoices.populate(model);
        model.put("users", administrationRepository.accounts());
        model.put("allLocations", administrationRepository.locations());
        model.put("hours", administrationRepository.openingHours());
        return model;
    }
}
