package rs.radionica.admin;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import rs.radionica.admin.repository.AdministrationRepository;
import rs.radionica.error.BusinessException;
import rs.radionica.shared.Audit;

class LocationManagementTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void occupiedLocationCannotBeDisabledOrShrunkBelowOccupancy() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "owner", "unused", List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
        var repository = mock(AdministrationRepository.class);
        var audit = mock(Audit.class);
        var service = new AdminService(repository, audit, null, null);
        when(repository.lockLocation(1)).thenReturn(java.util.Optional.of(java.util.Map.of("id", 1L)));
        when(repository.locationOccupancy(1)).thenReturn(4L);
        assertThrows(BusinessException.class, () -> service.updateLocation(1, "Polica", 3, true));
        assertThrows(BusinessException.class, () -> service.updateLocation(1, "Polica", 4, false));
        verify(repository, never()).updateLocation(anyLong(), anyString(), anyInt(), anyBoolean());
        service.updateLocation(1, "Polica", 5, true);
        verify(repository).updateLocation(1, "Polica", 5, true);
    }
}
