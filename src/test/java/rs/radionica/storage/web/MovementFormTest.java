package rs.radionica.storage.web;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import rs.radionica.orders.OrderService;
import rs.radionica.storage.SeasonalService;
import rs.radionica.storage.StorageService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MovementFormTest {
    @Test
    void issueDoesNotRequireStoragePeriodFields() throws Exception {
        var storage = mock(StorageService.class);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(new StorageActionController(
                        mock(OrderService.class), storage, mock(SeasonalService.class)))
                .setValidator(validator).build();
        var key = UUID.randomUUID();
        mvc.perform(post("/orders/4/storage").param("action", "ISSUE").param("set", "5")
                        .param("note", "Kupac").param("requestKey", key.toString()))
                .andExpect(status().is3xxRedirection());
        verify(storage).issue(5, 4, "Kupac", key);
    }
}
