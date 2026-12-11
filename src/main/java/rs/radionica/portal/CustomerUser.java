package rs.radionica.portal;

import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

public final class CustomerUser extends User {
    private final long customerId;
    private final long accessVersion;

    public CustomerUser(long customerId, long accessVersion, String username, String passwordHash) {
        super(username, passwordHash, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        this.customerId = customerId;
        this.accessVersion = accessVersion;
    }

    public long customerId() { return customerId; }
    public long accessVersion() { return accessVersion; }
}
