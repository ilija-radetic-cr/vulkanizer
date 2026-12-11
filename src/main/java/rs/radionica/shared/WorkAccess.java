package rs.radionica.shared;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import rs.radionica.shared.repository.WorkAccessRepository;

@Service
public class WorkAccess {
    private final WorkAccessRepository repository;

    public WorkAccess(WorkAccessRepository repository) {
        this.repository = repository;
    }

    public void requireOrder(long orderId) {
        if (Actor.mechanic() && !Actor.reception() && repository.assignedOrder(orderId, Actor.name()) == 0)
            throw new AccessDeniedException("Nalog nije dodeljen korisniku.");
    }

    public void requireSet(long setId) {
        if (Actor.mechanic() && !Actor.reception() && repository.assignedSet(setId, Actor.name()) == 0)
            throw new AccessDeniedException("Komplet nije povezan sa dodeljenim nalogom.");
    }
}
