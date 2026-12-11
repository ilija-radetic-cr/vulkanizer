package rs.radionica.scheduling;

import java.sql.Time;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.error.BusinessException;
import rs.radionica.scheduling.repository.ScheduleRepository;
import rs.radionica.shared.Audit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VehicleBookingTest {
    @Test void rejectsWrongSetAndOverlappingVehicleEvenWithDifferentResources() {
        var repository = mock(ScheduleRepository.class);
        var customers = mock(CustomerRepository.class);
        var schedule = new ScheduleService(repository,mock(Audit.class),mock(AccountRepository.class),customers);
        var start = LocalDate.now(ScheduleService.ZONE).plusDays(2).atTime(10,0);
        when(customers.activeCustomer(2)).thenReturn(java.util.Optional.of(Map.of("phone","061111")));
        when(repository.lockStoredSet(5L,2)).thenReturn(java.util.Optional.of(Map.of("vehicle_id",8L)));
        assertThrows(BusinessException.class, () -> schedule.book(null,2,9L,"Zamena","Poziv",start,30,1,3,5L,"",0));
        when(repository.openingHours(anyInt())).thenReturn(java.util.Optional.of(Map.of("opens",Time.valueOf("08:00:00"),"closes",Time.valueOf("17:00:00"))));
        when(repository.vehicleBusy(eq(9L),isNull(),any(),any())).thenReturn(true);
        assertThrows(BusinessException.class, () -> schedule.book(null,2,9L,"Pregled","Poziv",start,30,2,4,null,"",0));
        verify(repository,never()).insertBooking(any());
    }
}
