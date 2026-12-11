package rs.radionica.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.portal.CustomerUser;
import rs.radionica.portal.repository.PortalRepository;

final class SessionAccessFilter extends OncePerRequestFilter {
    private final AccountRepository accountRepository;
    private final PortalRepository portalRepository;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    SessionAccessFilter(AccountRepository accountRepository, PortalRepository portalRepository) {
        this.accountRepository = accountRepository;
        this.portalRepository = portalRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !isCurrent(auth)) {
            logout.logout(request, response, auth);
            response.sendRedirect(request.getContextPath() + "/login?accessChanged");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isCurrent(Authentication auth) {
        if (auth.getPrincipal() instanceof WorkshopUser user)
            return accountRepository.countCurrentSessions(user.accountId(), user.accessVersion()) == 1;
        if (auth.getPrincipal() instanceof CustomerUser user)
            return portalRepository.activeSession(user.customerId(), user.accessVersion()) == 1;
        return false;
    }
}
