package rs.radionica.shared;

import org.springframework.stereotype.Component;
import rs.radionica.shared.repository.AuditRepository;

@Component
public class Audit {
    private final AuditRepository auditRepository;

    public Audit(AuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    public void log(String entity, long id, String action, String detail) {
        auditRepository.append(entity, id, action, detail, Actor.name());
    }
}
