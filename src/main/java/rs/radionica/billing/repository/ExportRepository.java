package rs.radionica.billing.repository;

import java.time.LocalDate;
import java.util.function.Consumer;
import rs.radionica.shared.transaction.Transactions;
import org.springframework.stereotype.Repository;

@Repository
public class ExportRepository {
    private final Transactions transactions;

    public ExportRepository(Transactions transactions) {
        this.transactions = transactions;
    }

    public void ordersForExport(boolean open, String pattern, String q, Consumer<Object[]> consumer) {
        transactions.withHandle(handle -> {
            handle.createQuery("""
                SELECT id,subject,contact,status,arrived_at,handed_at
                FROM work_order
                WHERE (NOT cast(:open AS boolean) OR status NOT IN ('HANDED','CANCELLED'))
                  AND (subject ILIKE :pattern OR contact ILIKE :pattern OR id::text=:query)
                ORDER BY id
                """)
                .bind("open", open)
                .bind("pattern", pattern)
                .bind("query", q)
                .setFetchSize(200)
                .map((rs, context) -> new Object[] {
                        rs.getObject(1), rs.getObject(2), rs.getObject(3),
                        rs.getObject(4), rs.getObject(5), rs.getObject(6)
                })
                .forEach(consumer);
            return null;
        });
    }

    public void paymentsForExport(LocalDate from, LocalDate to, Consumer<Object[]> consumer) {
        transactions.withHandle(handle -> {
            handle.createQuery("""
                SELECT id,order_id,kind,amount,method,created_at,actor FROM payment
                WHERE (created_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from AND :to
                ORDER BY id
                """)
                .bind("from", from)
                .bind("to", to)
                .setFetchSize(200)
                .map((rs, context) -> new Object[] {
                        rs.getObject(1), rs.getObject(2), rs.getObject(3), rs.getObject(4),
                        rs.getObject(5), rs.getObject(6), rs.getObject(7)
                })
                .forEach(consumer);
            return null;
        });
    }
}
