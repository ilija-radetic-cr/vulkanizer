package rs.radionica.billing.web;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import rs.radionica.billing.BillingService;
import rs.radionica.orders.OrderQueryService;
import rs.radionica.orders.OrderService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaymentFormTest {
    @Test
    void invalidAmountReturnsToOrderWithoutRecordingPayment() throws Exception {
        var billing = mock(BillingService.class);
        var queries = mock(OrderQueryService.class);
        when(queries.order(4)).thenReturn(Map.of("o", Map.of("id", 4)));
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(
                new BillingActionController(mock(OrderService.class), billing, queries))
                .setValidator(validator).build();
        mvc.perform(post("/orders/4/pay").param("requestKey", UUID.randomUUID().toString())
                        .param("amount", "-1").param("method", "CASH"))
                .andExpect(status().isOk()).andExpect(view().name("order"))
                .andExpect(model().attributeHasFieldErrors("paymentForm", "amount"));
        verifyNoInteractions(billing);
    }

    @Test
    void reversalWithoutReasonReturnsValidationError() throws Exception {
        var billing = mock(BillingService.class);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(new BillingActionController(
                        mock(OrderService.class), billing, mock(OrderQueryService.class)))
                .setControllerAdvice(new rs.radionica.error.GlobalExceptionHandler())
                .setValidator(validator).build();
        mvc.perform(post("/orders/4/reverse").param("version", "0").param("payment", "2")
                        .param("requestKey", UUID.randomUUID().toString())
                        .param("amount", "10").param("kind", "REFUND").param("reason", " "))
                .andExpect(status().isBadRequest())
                .andExpect(model().attribute("message", "Unesite razlog korekcije."));
        verifyNoInteractions(billing);
    }
}
