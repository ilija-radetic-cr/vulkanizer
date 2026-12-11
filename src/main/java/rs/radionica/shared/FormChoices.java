package rs.radionica.shared;

import java.util.Map;
import org.springframework.stereotype.Component;
import rs.radionica.shared.repository.ChoiceRepository;

@Component
public class FormChoices {
    private final ChoiceRepository choiceRepository;
    public FormChoices(ChoiceRepository choiceRepository) {
        this.choiceRepository = choiceRepository;
    }

    public void populateOrder(Map<String, Object> model) {
        model.put("services", choiceRepository.activeServices());
        model.put("bays", choiceRepository.activeBays());
        model.put("mechanics", choiceRepository.activeMechanics());
        model.put("locations", Actor.reception() ? choiceRepository.activeLocations() : choiceRepository.locationsForWork());
    }

    public void populate(Map<String, Object> m) {
        m.put("customers", Actor.reception() ? choiceRepository.activeCustomers() : java.util.List.of());
        m.put("vehicles", Actor.reception() ? choiceRepository.activeVehicles() : java.util.List.of());
        m.put("services", choiceRepository.activeServices());
        m.put("bays", choiceRepository.activeBays());
        m.put("mechanics", choiceRepository.activeMechanics());
        m.put("locations", Actor.reception() ? choiceRepository.activeLocations() : choiceRepository.locationsForWork());
        m.put("sets", Actor.reception() ? choiceRepository.activeSets() : java.util.List.of());
    }
}
