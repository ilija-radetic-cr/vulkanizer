package rs.radionica.orders;

import org.springframework.stereotype.Service;
import rs.radionica.orders.repository.DraftRepository;
import rs.radionica.shared.Rules;

@Service
public class DraftService {
    private final DraftRepository draftRepository;

    public DraftService(DraftRepository draftRepository) {
        this.draftRepository = draftRepository;
    }

    public void save(long accountId, String username, String body) {
        draftRepository.saveDraft(accountId, username, Rules.text(body, 4000));
    }

    public void delete(long id, long accountId) {
        draftRepository.deleteDraft(id, accountId);
    }
}
