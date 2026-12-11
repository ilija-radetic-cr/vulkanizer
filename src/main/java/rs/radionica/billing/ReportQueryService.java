package rs.radionica.billing;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.billing.repository.ReportRepository;
import rs.radionica.shared.Rules;

@Service
public class ReportQueryService {
    private final ReportRepository reportRepository;

    public ReportQueryService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    public Map<String, Object> reports(LocalDate from, LocalDate to) {
        Map<String, Object> model = new LinkedHashMap<>();
        if (from == null)
            from = LocalDate.now(rs.radionica.scheduling.ScheduleService.ZONE).withDayOfMonth(1);
        if (to == null)
            to = LocalDate.now(rs.radionica.scheduling.ScheduleService.ZONE);
        Rules.require(!to.isBefore(from), "Neispravan period.");
        model.put("from", from);
        model.put("to", to);
        model.put("debts", reportRepository.openBalances());
        model.put("totals", reportRepository.paymentTotals(from, to));
        model.put("byMethod", reportRepository.paymentsByMethod(from, to));
        model.put("billed", reportRepository.billedTotal(from, to).get("total"));
        model.put("times", reportRepository.workingTime(from, to));
        model.put("expiring", reportRepository.expiringPeriods());
        model.put("seasonal", reportRepository.seasonalResults(from, to));
        return model;
    }
}
