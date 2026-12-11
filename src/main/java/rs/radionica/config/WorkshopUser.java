package rs.radionica.config;

import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/** Identifies the account and access settings that were checked at sign-in. */
public final class WorkshopUser extends User {
    private static final long serialVersionUID = 1L;
    private final long accountId;
    private final long accessVersion;

    WorkshopUser(long accountId, long accessVersion, String username, String passwordHash, String role) {
        super(username, passwordHash, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        this.accountId = accountId;
        this.accessVersion = accessVersion;
    }

    public long accountId() {
        return accountId;
    }
    long accessVersion() {
        return accessVersion;
    }
}
