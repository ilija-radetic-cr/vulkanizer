package rs.radionica.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.config.repository.BootstrapRepository;
import rs.radionica.shared.Rules;

@Component
public class Bootstrap implements ApplicationRunner {
    private final BootstrapRepository bootstrapRepository;
    private final PasswordEncoder encoder;
    private final String password;
    private final boolean demo;

    public Bootstrap(BootstrapRepository bootstrapRepository, PasswordEncoder encoder,
            @Value("${app.admin-password}") String password, @Value("${app.demo}") boolean demo) {
        this.bootstrapRepository = bootstrapRepository;
        this.encoder = encoder;
        this.password = password;
        this.demo = demo;
    }

    @Override
    @JdbiTransaction
    public void run(ApplicationArguments args) {
        bootstrapRepository.lockBootstrap();
        if (bootstrapRepository.accountCount() == 0) {
            Rules.require(password.length() >= 12, "Postavite APP_ADMIN_PASSWORD (najmanje 12 znakova).");
            bootstrapRepository.createOwner(encoder.encode(password));
        }
        if (demo && bootstrapRepository.customerCount() == 0) {
            bootstrapRepository.insertDemoCustomers();
            bootstrapRepository.insertGolf();
            bootstrapRepository.insertFabia();
        }
    }
}
