package rs.radionica.billing.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jdbi.v3.sqlobject.SingleValue;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface ReportRepository {
    @SqlQuery("""
                SELECT w.id,w.subject,w.contact,w.status,b.*
                FROM work_order w
                JOIN balance b ON b.order_id=w.id
                WHERE b.due<>0
                ORDER BY w.id
                """)
    List<Map<String, Object>> openBalances();

    @SqlQuery("""
                SELECT coalesce(sum(CASE WHEN kind='PAYMENT' THEN amount ELSE 0 END),0) payments,coalesce(sum(CASE WHEN kind='REFUND' THEN amount ELSE 0 END),0) refunds,coalesce(sum(CASE WHEN kind='VOID' THEN amount ELSE 0 END),0) voids
                FROM payment
                WHERE (created_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from
                AND :to
                """)
    @SingleValue
    Map<String, Object> paymentTotals(@Bind("from") LocalDate from, @Bind("to") LocalDate to);

    @SqlQuery("""
                SELECT method,sum(CASE WHEN kind='PAYMENT' THEN amount ELSE -amount END) AS net
                FROM payment WHERE (created_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from AND :to
                GROUP BY method ORDER BY method
                """)
    List<Map<String, Object>> paymentsByMethod(@Bind("from") LocalDate from, @Bind("to") LocalDate to);

    @SqlQuery("""
                SELECT coalesce(sum(change_amount),0) total
                FROM bill_activity
                WHERE (created_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from
                AND :to
                """)
    @SingleValue
    Map<String, Object> billedTotal(@Bind("from") LocalDate from, @Bind("to") LocalDate to);

    @SqlQuery("""
                SELECT count(*) count,coalesce(round(avg(minutes),1),0) minutes
                FROM (SELECT order_id,sum(extract(epoch
                FROM ended_at-started_at))/60 minutes
                FROM work_interval
                WHERE ended_at IS NOT NULL
                AND (ended_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from
                AND :to
                GROUP BY order_id)t
                """)
    @SingleValue
    Map<String, Object> workingTime(@Bind("from") LocalDate from, @Bind("to") LocalDate to);

    @SqlQuery("""
                SELECT s.label,p.due_date,c.name,c.phone
                FROM storage_period p
                JOIN tyre_set s ON s.id=p.set_id
                JOIN customer c ON c.id=s.customer_id
                WHERE p.ended_at IS NULL
                AND p.due_date<=(now() AT TIME ZONE 'Europe/Belgrade')::date+14
                ORDER BY p.due_date
                """)
    List<Map<String, Object>> expiringPeriods();

    @SqlQuery("""
                SELECT count(DISTINCT p.set_id) AS contacted,count(*) AS calls,
                  count(*) FILTER (WHERE a.status='COMPLETED') AS visits,
                  count(*) FILTER (WHERE a.status='COMPLETED' AND visit_balance.paid>0 AND visit_balance.due=0) AS paid_visits,
                  count(*) FILTER (WHERE renew.paid>0 AND renew.due=0) AS renewals
                FROM seasonal_contact c JOIN storage_period p ON p.id=c.period_id
                LEFT JOIN appointment a ON a.id=c.appointment_id AND a.set_id=p.set_id
                LEFT JOIN work_order w ON w.appointment_id=a.id LEFT JOIN balance visit_balance ON visit_balance.order_id=w.id
                LEFT JOIN balance renew ON renew.order_id=c.renewal_order_id
                WHERE (c.created_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from AND :to
                """)
    @SingleValue
    Map<String, Object> seasonalResults(@Bind("from") LocalDate from, @Bind("to") LocalDate to);

}
