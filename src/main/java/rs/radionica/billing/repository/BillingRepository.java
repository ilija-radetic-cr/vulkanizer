package rs.radionica.billing.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.sqlobject.SingleValue;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface BillingRepository {
    @SqlQuery("SELECT coalesce(max(revision),0) FROM bill WHERE order_id=:id")
    long lastRevision(@Bind("id") long id);

    @SqlQuery("SELECT * FROM order_item WHERE order_id=:id AND done AND approval='APPROVED' ORDER BY id")
    List<Map<String, Object>> billableItems(@Bind("id") long id);

    @SqlQuery("""
                INSERT INTO bill(order_id,revision,subtotal,discount,total,reason,actor,snapshot)
                VALUES(:id,:revision,:subtotal,:discount,:total,:reason,:actorName,:snapshot)
                 RETURNING id
                """)
    long insertBill(@Bind("id") long id, @Bind("revision") long revision, @Bind("subtotal") BigDecimal subtotal, @Bind("discount") BigDecimal discount, @Bind("total") BigDecimal total, @Bind("reason") String reason, @Bind("actorName") String actorName, @Bind("snapshot") String snapshot);

    @SqlUpdate("UPDATE work_order SET bill_needs_revision=false,version=version+1 WHERE id=:id")
    void markBillCurrent(@Bind("id") long id);

    @SqlQuery("SELECT * FROM balance WHERE order_id=:id")
    Optional<Map<String, Object>> balance(@Bind("id") long id);

    @SqlUpdate("""
                INSERT INTO payment(request_key,order_id,kind,amount,method,reason,actor)
                VALUES(:key,:id,'PAYMENT',:amount,:method,'Uplata',:actorName)
                """)
    void insertPayment(@Bind("key") UUID key, @Bind("id") long id, @Bind("amount") BigDecimal amount, @Bind("method") String method, @Bind("actorName") String actorName);

    @SqlQuery("SELECT * FROM payment WHERE id=:payment AND kind='PAYMENT'")
    Optional<Map<String, Object>> originalPayment(@Bind("payment") long payment);

    @SqlQuery("SELECT coalesce(sum(amount),0) amount FROM payment WHERE original_id=:payment")
    @SingleValue
    Map<String, Object> reversedAmount(@Bind("payment") long payment);

    @SqlUpdate("""
                INSERT INTO payment(request_key,order_id,original_id,kind,amount,method,reason,actor)
                VALUES(:key,:id,:payment,:kind,:amount,:method,:reason,:actorName)
                """)
    void insertReversal(@Bind("key") UUID key, @Bind("id") long id, @Bind("payment") long payment, @Bind("kind") String kind, @Bind("amount") BigDecimal amount, @Bind("method") String method, @Bind("reason") String reason, @Bind("actorName") String actorName);

    @SqlQuery("SELECT * FROM payment WHERE request_key=:key")
    List<Map<String, Object>> findPaymentByKey(@Bind("key") UUID key);

    @SqlQuery("""
                SELECT s.id FROM tyre_set s JOIN appointment a ON a.set_id = s.id
                JOIN work_order w ON w.appointment_id = a.id
                WHERE w.id = :orderId FOR SHARE OF s
                """)
    List<Map<String, Object>> lockPlannedSet(@Bind("orderId") long orderId);

    @SqlQuery("SELECT label, issue_movement_id FROM planned_issue WHERE order_id=:orderId")
    List<Map<String, Object>> plannedIssue(@Bind("orderId") long orderId);

    @SqlUpdate("""
                UPDATE work_order w SET has_contact=true,
                  contact=concat_ws(' / ', c.name, nullif(trim(c.phone),''), nullif(trim(c.email),''))
                FROM customer c WHERE w.id=:id AND c.id=w.customer_id AND (trim(c.phone)<>'' OR trim(c.email)<>'')
                """)
    int fillCustomerContact(@Bind("id") long id);

    @SqlUpdate("""
                UPDATE work_order
                SET status='HANDED', handed_at=now(), handed_issue_id=:issued, version=version+1
                WHERE id=:id
                """)
    void handOver(@Bind("issued") Long issued, @Bind("id") long id);

    @SqlUpdate("UPDATE appointment SET status='COMPLETED',version=version+1 WHERE id=:appointment AND status='ARRIVED'")
    void completeAppointment(@Bind("appointment") long appointment);

    @SqlQuery("SELECT id FROM payment WHERE id=:paymentId AND order_id=:id")
    Optional<Long> requireOrderPayment(@Bind("paymentId") long paymentId, @Bind("id") long id);

}
