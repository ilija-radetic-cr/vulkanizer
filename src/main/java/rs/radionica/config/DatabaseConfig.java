package rs.radionica.config;

import javax.sql.DataSource;
import java.util.Map;
import rs.radionica.shared.transaction.Transactions;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.generic.GenericType;
import org.jdbi.v3.core.mapper.MapMapper;
import org.jdbi.v3.sqlobject.SqlObjectPlugin;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import rs.radionica.orders.repository.DraftRepository;
import rs.radionica.scheduling.repository.ScheduleRepository;
import rs.radionica.orders.repository.OrderViewRepository;
import rs.radionica.orders.repository.OrderRepository;
import rs.radionica.portal.repository.PortalRepository;
import rs.radionica.stock.StockRepository;
import rs.radionica.storage.repository.StorageRepository;
import rs.radionica.admin.repository.AdministrationRepository;
import rs.radionica.billing.repository.BillingRepository;
import rs.radionica.storage.repository.StorageViewRepository;
import rs.radionica.scheduling.repository.ScheduleViewRepository;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.storage.repository.SeasonalRepository;
import rs.radionica.billing.repository.ReportRepository;
import rs.radionica.printing.PrintRepository;
import rs.radionica.dashboard.DashboardRepository;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.config.repository.BootstrapRepository;
import rs.radionica.shared.repository.AuditRepository;
import rs.radionica.shared.repository.ChoiceRepository;
import rs.radionica.shared.repository.WorkAccessRepository;

@Configuration
public class DatabaseConfig {
    @Bean
    Jdbi jdbi(DataSource dataSource) {
        return Jdbi.create(dataSource)
                .installPlugin(new SqlObjectPlugin())
                .registerRowMapper(new GenericType<Map<String, Object>>() {}, new MapMapper());
    }

    @Bean
    BootstrapRepository bootstrapRepository(Transactions transactions) {
        return transactions.repository(BootstrapRepository.class);
    }

    @Bean
    AccountRepository accountRepository(Transactions transactions) {
        return transactions.repository(AccountRepository.class);
    }

    @Bean
    DashboardRepository dashboardRepository(Transactions transactions) {
        return transactions.repository(DashboardRepository.class);
    }

    @Bean
    PrintRepository printRepository(Transactions transactions) {
        return transactions.repository(PrintRepository.class);
    }

    @Bean
    ReportRepository reportRepository(Transactions transactions) {
        return transactions.repository(ReportRepository.class);
    }

    @Bean
    SeasonalRepository seasonalRepository(Transactions transactions) {
        return transactions.repository(SeasonalRepository.class);
    }

    @Bean
    CatalogRepository catalogRepository(Transactions transactions) {
        return transactions.repository(CatalogRepository.class);
    }

    @Bean
    CustomerRepository customerRepository(Transactions transactions) {
        return transactions.repository(CustomerRepository.class);
    }

    @Bean
    ScheduleViewRepository scheduleViewRepository(Transactions transactions) {
        return transactions.repository(ScheduleViewRepository.class);
    }

    @Bean
    StorageViewRepository storageViewRepository(Transactions transactions) {
        return transactions.repository(StorageViewRepository.class);
    }

    @Bean
    BillingRepository billingRepository(Transactions transactions) {
        return transactions.repository(BillingRepository.class);
    }

    @Bean
    AdministrationRepository administrationRepository(Transactions transactions) {
        return transactions.repository(AdministrationRepository.class);
    }

    @Bean
    StorageRepository storageRepository(Transactions transactions) {
        return transactions.repository(StorageRepository.class);
    }

    @Bean
    StockRepository stockRepository(Transactions transactions) {
        return transactions.repository(StockRepository.class);
    }

    @Bean
    PortalRepository portalRepository(Transactions transactions) {
        return transactions.repository(PortalRepository.class);
    }

    @Bean
    OrderRepository orderRepository(Transactions transactions) {
        return transactions.repository(OrderRepository.class);
    }

    @Bean
    OrderViewRepository orderViewRepository(Transactions transactions) {
        return transactions.repository(OrderViewRepository.class);
    }

    @Bean
    ScheduleRepository scheduleRepository(Transactions transactions) {
        return transactions.repository(ScheduleRepository.class);
    }

    @Bean
    DraftRepository draftRepository(Transactions transactions) {
        return transactions.repository(DraftRepository.class);
    }

    @Bean
    WorkAccessRepository workAccessRepository(Transactions transactions) {
        return transactions.repository(WorkAccessRepository.class);
    }

    @Bean
    ChoiceRepository choiceRepository(Transactions transactions) {
        return transactions.repository(ChoiceRepository.class);
    }

    @Bean
    AuditRepository auditRepository(Transactions transactions) {
        return transactions.repository(AuditRepository.class);
    }
}
