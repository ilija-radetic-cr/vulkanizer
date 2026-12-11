package rs.radionica.portal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.error.BusinessException;
import rs.radionica.portal.repository.PortalRepository;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.shared.RequestData;

class PortalServiceTest {
    final PortalRepository repository = mock(PortalRepository.class);
    final ScheduleService schedule = mock(ScheduleService.class);
    final CatalogRepository catalog = mock(CatalogRepository.class);
    final PortalService portal = new PortalService(repository, null, null, schedule, null, null, catalog);
    final LocalDateTime start = LocalDateTime.now(ScheduleService.ZONE).plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0);
    final UUID key = UUID.randomUUID();
    final Map<String,Object> slot = Map.of("starts_at",Timestamp.from(start.atZone(ScheduleService.ZONE).toInstant()),
            "mechanic_id",9L,"bay_id",4L);

    @BeforeEach void setup() {
        when(repository.bookingByKey(key)).thenReturn(java.util.Optional.empty());
        when(repository.bookableSet(3,45)).thenThrow(new BusinessException("Komplet više nije dostupan."));
        when(catalog.service(2L)).thenReturn(java.util.Optional.of(Map.of("name","Montaža","unit","kom","minutes",10,"per_unit",true,"bay_required",true)));
    }

    @Test void customerSeesAvailableTimesForTheDurationAndVehicle() {
        when(repository.ownedVehicle(3,6)).thenReturn(1L);
        when(schedule.customerSlots(start.toLocalDate(),7,40,true,6L)).thenReturn(List.of(slot));
        var offer = portal.availability(3,2,4,start.toLocalDate(),6L,null);
        assertEquals(40,offer.minutes());
        assertEquals(Map.of(start.toLocalDate(),List.of(start)),offer.days());
        assertEquals("Montaža · 4 kom",offer.description());
    }

    @Test void aStoredSetUsesItsRegisteredVehicleForAvailability() {
        when(repository.bookableSet(3,8)).thenReturn(java.util.Optional.of(Map.of("vehicle_id",6L)));
        when(repository.ownedVehicle(3,6)).thenReturn(1L);
        portal.availability(3,2,4,start.toLocalDate(),null,8L);
        verify(schedule).customerSlots(start.toLocalDate(),7,40,true,6L);
        assertThrows(BusinessException.class, () -> portal.availability(3,2,4,start.toLocalDate(),7L,8L));
    }

    @Test void bookingRechecksCapacityUnderTheScheduleLockAndUsesCurrentResources() {
        when(schedule.customerSlots(start.toLocalDate(),1,40,true,null)).thenReturn(List.of(slot));
        when(schedule.bookWithOptionalBay(null,3,null,"Montaža · 4 kom","Portal",start,40,4L,9,null,"",0)).thenReturn(17L);
        assertEquals(17,portal.book(key,3,2,4,null,null,start,40,""));
        var sequence = inOrder(schedule,repository);
        sequence.verify(schedule).lockSchedule();
        sequence.verify(schedule).customerSlots(start.toLocalDate(),1,40,true,null);
        sequence.verify(schedule).bookWithOptionalBay(null,3,null,"Montaža · 4 kom","Portal",start,40,4L,9,null,"",0);
        sequence.verify(repository).identifyBooking(eq(17L),eq(key),anyString());
    }

    @Test void unavailableTimeChangedDurationAndAnotherCustomersSetCannotBeBooked() {
        assertThrows(BusinessException.class, () -> portal.book(key,3,2,4,null,null,start,40,""));
        assertThrows(BusinessException.class, () -> portal.book(key,3,2,4,null,null,start,10,""));
        assertThrows(BusinessException.class, () -> portal.book(key,3,2,4,null,45L,start,40,""));
        verify(repository,never()).identifyBooking(anyLong(),any(),anyString());
    }

    @Test void retryReturnsTheSameBookingEvenWhenTheTimeAndServiceAreNoLongerOffered() {
        String submitted = RequestData.encode(2L,4,null,null,start,40,"");
        when(repository.bookingByKey(key)).thenReturn(java.util.Optional.of(Map.of("customer_id",3L,"id",17L,"portal_booking_input",submitted)));
        assertEquals(17L,portal.book(key,3,2,4,null,null,start,40,""));
        assertThrows(BusinessException.class, () -> portal.book(key,3,2,4,null,null,start.plusMinutes(15),40,""));
        assertThrows(BusinessException.class, () -> portal.book(key,5,2,4,null,null,start,40,""));
        verifyNoInteractions(catalog);
    }
}
