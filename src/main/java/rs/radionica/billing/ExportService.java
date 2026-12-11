package rs.radionica.billing;

import java.time.LocalDate;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.billing.repository.ExportRepository;

@Service
public class ExportService {
    private final ExportRepository exportRepository;

    public ExportService(ExportRepository exportRepository) {
        this.exportRepository = exportRepository;
    }

    @JdbiTransaction(readOnly = true)
    public void orders(String q, boolean open, Consumer<Object[]> consumer) {
        exportRepository.ordersForExport(open, "%" + q + "%", q, consumer);
    }

    @JdbiTransaction(readOnly = true)
    public void payments(LocalDate from, LocalDate to, Consumer<Object[]> consumer) {
        exportRepository.paymentsForExport(from, to, consumer);
    }
}
