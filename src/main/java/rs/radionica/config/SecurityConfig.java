package rs.radionica.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.shared.Values;
import rs.radionica.portal.CustomerUser;
import rs.radionica.portal.repository.PortalRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService users(AccountRepository accountRepository, PortalRepository portalRepository) {
        return username -> {
            var employees = accountRepository.findActiveAccount(username);
            if (!employees.isEmpty()) {
                var account = employees.getFirst();
                return new WorkshopUser(Values.id(account, "id"), Values.id(account, "access_version"), username,
                        Values.str(account, "password_hash"), Values.str(account, "role"));
            }
            if (username.startsWith("kupac:")) {
                var customer = portalRepository.account(username).stream().findFirst().orElseThrow(
                        () -> new UsernameNotFoundException("Nepoznat nalog"));
                return new CustomerUser(Values.id(customer, "customer_id"), Values.id(customer, "access_version"),
                        username, Values.str(customer, "password_hash"));
            }
            throw new UsernameNotFoundException("Nepoznat nalog");
        };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AccountRepository accountRepository, PortalRepository portalRepository) throws Exception {
        // The session context is already available here; form login and MVC run later.
        return http
                .addFilterAfter(new SessionAccessFilter(accountRepository, portalRepository), SecurityContextHolderFilter.class)
                .authorizeHttpRequests(auth
                        -> auth.requestMatchers("/style.css", "/app.js", "/login", "/error")
                                .permitAll()
                                .requestMatchers("/portal", "/portal/**").hasRole("CUSTOMER")
                                .anyRequest().hasAnyRole("OWNER", "RECEPTION", "MECHANIC"))
                .formLogin(form -> form.loginPage("/login").successHandler((request, response, authentication) -> response.sendRedirect(
                        request.getContextPath() + (authentication.getPrincipal() instanceof CustomerUser ? "/portal" : "/"))).permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .build();
    }
}
