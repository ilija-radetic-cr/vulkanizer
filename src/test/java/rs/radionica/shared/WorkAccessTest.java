package rs.radionica.shared;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import rs.radionica.shared.repository.WorkAccessRepository;

class WorkAccessTest {
    private final WorkAccess access = new WorkAccess(new AssignedWork());

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(String name, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                name, "unused", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @Test
    void mechanicCanAccessOnlyAssignedWorkAndSets() {
        signIn("mechanic", "MECHANIC");
        assertDoesNotThrow(() -> access.requireOrder(1));
        assertDoesNotThrow(() -> access.requireSet(2));
        assertThrows(AccessDeniedException.class, () -> access.requireOrder(3));
        assertThrows(AccessDeniedException.class, () -> access.requireSet(4));
    }

    @Test
    void receptionCanAccessOtherWorkAndSets() {
        signIn("reception", "RECEPTION");
        assertDoesNotThrow(() -> access.requireOrder(3));
        assertDoesNotThrow(() -> access.requireSet(4));
    }

    private static class AssignedWork implements WorkAccessRepository {

        @Override
        public long assignedOrder(long orderId, String username) {
            return username.equals("mechanic") && orderId == 1 ? 1 : 0;
        }

        @Override
        public long assignedSet(long setId, String username) {
            return username.equals("mechanic") && setId == 2 ? 1 : 0;
        }
    }
}
