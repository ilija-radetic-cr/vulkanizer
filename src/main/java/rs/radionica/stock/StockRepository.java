package rs.radionica.stock;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface StockRepository {
    @SqlQuery("""
                SELECT * FROM stock_balance WHERE (sku ILIKE ('%' || :query || '%') OR name ILIKE ('%' || :query || '%'))
                  AND (NOT :low OR available <= minimum) ORDER BY sku LIMIT 31 OFFSET :offset
                """)
    List<Map<String, Object>> search(@Bind("query") String query, @Bind("low") boolean low, @Bind("offset") long offset);

    @SqlQuery("""
                SELECT m.*,i.order_id,p.supplier,p.reference FROM stock_movement m
                LEFT JOIN order_item i ON i.id=m.item_id LEFT JOIN stock_purchase p ON p.id=m.purchase_id
                WHERE m.product_id=:product ORDER BY m.id DESC LIMIT 50
                """)
    List<Map<String, Object>> history(@Bind("product") long product);

    @SqlQuery("""
                SELECT i.order_id,w.subject,sum(i.quantity) AS quantity FROM order_item i
                JOIN work_order w ON w.id=i.order_id WHERE i.product_id=:product AND i.approval='APPROVED'
                  AND NOT i.done AND w.status NOT IN ('CANCELLED','HANDED')
                GROUP BY i.order_id,w.subject ORDER BY i.order_id
                """)
    List<Map<String, Object>> reservations(@Bind("product") long product);

    @SqlQuery("SELECT * FROM stock_balance WHERE id=:product")
    Optional<Map<String, Object>> balance(@Bind("product") long product);

    @SqlQuery("SELECT id FROM stock_product WHERE id=:product FOR UPDATE")
    Optional<Long> lock(@Bind("product") long product);

    @SqlQuery("INSERT INTO stock_product(sku,name,price,minimum) VALUES(:sku,:name,:price,:minimum) RETURNING id")
    long create(@Bind("sku") String sku, @Bind("name") String name, @Bind("price") BigDecimal price, @Bind("minimum") int minimum);

    @SqlUpdate("UPDATE stock_product SET price=:price,minimum=:minimum,version=version+1 WHERE id=:product AND version=:version")
    int update(@Bind("product") long product, @Bind("version") int version, @Bind("price") BigDecimal price, @Bind("minimum") int minimum);

    @SqlQuery("SELECT product_id,purchase_id,kind,quantity,reason FROM stock_movement WHERE request_key=:key")
    Optional<Map<String, Object>> recorded(@Bind("key") UUID key);

    @SqlQuery("SELECT * FROM outstanding_purchase WHERE product_id=:product ORDER BY expected,id")
    List<Map<String, Object>> purchases(@Bind("product") long product);

    @SqlQuery("SELECT * FROM stock_purchase WHERE request_key=:key")
    Optional<Map<String, Object>> purchaseForKey(@Bind("key") UUID key);

    @SqlQuery("SELECT * FROM outstanding_purchase WHERE product_id=:product AND id=:purchase")
    Optional<Map<String, Object>> outstanding(@Bind("product") long product, @Bind("purchase") long purchase);

    @SqlUpdate("""
                INSERT INTO stock_purchase(product_id,request_key,supplier,reference,expected,quantity,actor)
                VALUES(:product,:key,:supplier,:reference,:expected,:quantity,:actor)
                """)
    void purchase(@Bind("product") long product, @Bind("key") UUID key, @Bind("supplier") String supplier, @Bind("reference") String reference, @Bind("expected") java.time.LocalDate expected, @Bind("quantity") int quantity, @Bind("actor") String actor);

    @SqlUpdate("UPDATE stock_purchase SET closed=true WHERE id=:purchase")
    void closePurchase(@Bind("purchase") long purchase);

    @SqlUpdate("""
                INSERT INTO stock_movement(product_id,item_id,purchase_id,request_key,kind,quantity,reason,actor)
                VALUES(:product,:item,:purchase,cast(:key AS uuid),:kind,:quantity,:reason,:actor)
                """)
    void movement(@Bind("product") long product, @Bind("item") Long item, @Bind("purchase") Long purchase, @Bind("key") UUID key, @Bind("kind") String kind, @Bind("quantity") int quantity, @Bind("reason") String reason, @Bind("actor") String actor);

    @SqlQuery("""
                INSERT INTO order_item(order_id,product_id,description,unit,quantity,price,approval)
                VALUES(:order,:product,:description,'kom',:quantity,:price,'APPROVED')
                 RETURNING id
                """)
    long reserve(@Bind("order") long order, @Bind("product") long product, @Bind("description") String description, @Bind("quantity") int quantity, @Bind("price") BigDecimal price);

    @SqlUpdate("UPDATE order_item SET done=false,approval='REJECTED' WHERE id=:item")
    void returnItem(@Bind("item") long item);

}
