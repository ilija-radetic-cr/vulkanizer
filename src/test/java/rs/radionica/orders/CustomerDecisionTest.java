package rs.radionica.orders;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import rs.radionica.error.BusinessException;
import rs.radionica.orders.repository.OrderRepository;
import rs.radionica.portal.CustomerUser;
import rs.radionica.shared.Audit;

class CustomerDecisionTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void customerDecisionUsesCustomerScopedLockAndRejectsStaleVersion() {
        var repository = mock(OrderRepository.class);
        var service = new OrderService(repository, mock(Audit.class), null, null, null, null);
        var customer = new CustomerUser(10, 0, "kupac:test", "unused");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                customer, "unused", customer.getAuthorities()));
        when(repository.lockCustomerOrder(20, 10)).thenReturn(java.util.Optional.of(Map.of("id", 20L, "version", 3, "status", "WORKING")));
        when(repository.orderItem(30, 20)).thenReturn(java.util.Optional.of(Map.of("done", false, "approval", "PENDING")));
        assertThrows(BusinessException.class, () -> service.customerDecision(20, 2, 30, true));
        verify(repository, never()).decideItem(anyString(), anyLong());
        service.customerDecision(20, 3, 30, true);
        verify(repository).decideItem("APPROVED", 30);
        verify(repository).incrementVersion(20);
    }

    @Test void employeeCannotSubmitCustomerDecision() {
        var repository = mock(OrderRepository.class);
        var service = new OrderService(repository, mock(Audit.class), null, null, null, null);
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> service.customerDecision(20, 1, 30, true));
        verifyNoInteractions(repository);
    }
}
