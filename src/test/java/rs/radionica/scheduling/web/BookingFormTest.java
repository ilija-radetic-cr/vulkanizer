package rs.radionica.scheduling.web;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import rs.radionica.admin.AdminService;
import rs.radionica.error.GlobalExceptionHandler;
import rs.radionica.scheduling.ScheduleService;
import rs.radionica.storage.SeasonalService;
import rs.radionica.storage.StorageService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BookingFormTest {
    @Test
    void missingCustomerDoesNotCreateAppointment() throws Exception {
        var schedule = mock(ScheduleService.class);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(new CalendarActionController(
                        mock(StorageService.class), schedule, mock(AdminService.class), mock(SeasonalService.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).setValidator(validator).build();
        mvc.perform(post("/schedule/save").param("slot", "2030-06-01T10:00|1|1")
                        .param("minutes", "30").param("description", "Pregled"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(schedule);
    }
}
