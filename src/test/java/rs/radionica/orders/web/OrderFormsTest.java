package rs.radionica.orders.web;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import rs.radionica.orders.DraftService;
import rs.radionica.orders.OrderQueryService;
import rs.radionica.orders.OrderService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderFormsTest {
    @Test
    void missingOptionalCheckboxRetainsExistingStateTransition() throws Exception {
        var orders = mock(OrderService.class);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(new OrderActionController(
                        orders, mock(DraftService.class), mock(OrderQueryService.class)))
                .setValidator(validator).build();
        mvc.perform(post("/orders/4/state").param("version", "2").param("next", "READY"))
                .andExpect(status().is3xxRedirection());
        verify(orders).state(4, 2, "READY", null, null, false, "");
    }

    @Test
    void packageParameterBindsToPackageId() throws Exception {
        var orders = mock(OrderService.class);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(new OrderActionController(
                        orders, mock(DraftService.class), mock(OrderQueryService.class)))
                .setValidator(validator).build();
        mvc.perform(post("/orders/4/package").param("version", "2").param("package", "3"))
                .andExpect(status().is3xxRedirection());
        verify(orders).pack(4, 2, 3);
    }
}
