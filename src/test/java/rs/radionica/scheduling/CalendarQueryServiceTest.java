package rs.radionica.scheduling;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.scheduling.repository.ScheduleViewRepository;
import rs.radionica.shared.FormChoices;
import rs.radionica.storage.repository.SeasonalRepository;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CalendarQueryServiceTest {
    @Test
    void quantityDeterminesDurationAndOptionalBay() {
        var catalog = mock(CatalogRepository.class);
        var schedule = mock(ScheduleService.class);
        when(catalog.service(3L)).thenReturn(java.util.Optional.of(Map.of("minutes", 10, "per_unit", true,
                "bay_required", false, "name", "Balansiranje")));
        var service = new CalendarQueryService(mock(SeasonalRepository.class), catalog,
                mock(ScheduleViewRepository.class), schedule, mock(FormChoices.class));
        var date = LocalDate.of(2030, 6, 1);
        var model = service.booking(null, null, 3L, null, new BigDecimal("4"), date);
        assertEquals(40, model.get("minutes"));
        assertEquals(false, model.get("bayRequired"));
        verify(schedule).slots(date, 40, null, false);
    }
}
