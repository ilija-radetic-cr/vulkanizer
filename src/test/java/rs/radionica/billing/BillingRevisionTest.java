package rs.radionica.billing;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import rs.radionica.billing.repository.BillingRepository;
import rs.radionica.error.BusinessException;
import rs.radionica.orders.OrderService;
import rs.radionica.shared.Audit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BillingRevisionTest {
    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void twoOpenCashierFormsCannotRecordTheSamePartialPaymentTwice() {
        var repository = mock(BillingRepository.class);
        var orders = mock(OrderService.class);
        var billing = new BillingService(repository, mock(Audit.class), orders);
        var key = java.util.UUID.randomUUID();
        when(orders.lock(1)).thenReturn(Map.of("version", 3), Map.of("version", 4));
        when(repository.balance(1)).thenReturn(java.util.Optional.of(Map.of("bill_id", 2L, "due", new BigDecimal("5000"))));
        billing.pay(1, key, BigDecimal.TEN, "TRANSFER", 3);
        assertThrows(BusinessException.class, () -> billing.pay(1, java.util.UUID.randomUUID(), BigDecimal.TEN, "TRANSFER", 3));
        when(repository.findPaymentByKey(key)).thenReturn(java.util.List.of(Map.of("order_id",1L,"kind","PAYMENT",
                "method","TRANSFER","reason","Uplata","amount",BigDecimal.TEN)));
        billing.pay(1, key, BigDecimal.TEN, "TRANSFER", 3);
        verify(repository,times(1)).insertPayment(any(),anyLong(),any(),anyString(),anyString());
        verify(orders,times(1)).touch(1);
    }

    @Test
    void cannotCreateDebtOnAnonymousHandedOrder() {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("owner", "", "ROLE_OWNER"));
        var repository = mock(BillingRepository.class);
        var orders = mock(OrderService.class);
        when(orders.lock(1)).thenReturn(Map.of("version", 2, "status", "HANDED",
                "subject", "Popravka", "contact", "", "has_contact", false));
        when(repository.lastRevision(1)).thenReturn(1L);
        when(repository.balance(1)).thenReturn(java.util.Optional.of(Map.of("paid", new BigDecimal("2000"))));
        var billing = new BillingService(repository, mock(Audit.class), orders);
        assertThrows(BusinessException.class,
                () -> billing.close(1, 2, BigDecimal.ZERO, "Ispravka", new BigDecimal("2500")));
        verify(repository, never()).insertBill(anyLong(), anyLong(), any(), any(), any(), any(), any(), any());
    }
}
