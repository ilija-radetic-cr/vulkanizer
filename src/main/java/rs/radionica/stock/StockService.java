package rs.radionica.stock;

import static rs.radionica.shared.Values.decimal;
import static rs.radionica.shared.Values.id;
import static rs.radionica.shared.Values.str;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.orders.OrderService;
import rs.radionica.orders.repository.OrderRepository;
import rs.radionica.shared.Actor;
import rs.radionica.shared.Audit;
import rs.radionica.shared.Rules;

@Service
public class StockService {
    private final StockRepository stock;
    private final OrderService orders;
    private final OrderRepository items;
    private final Audit audit;

    public StockService(StockRepository stock, OrderService orders, OrderRepository items, Audit audit) {
        this.stock = stock;
        this.orders = orders;
        this.items = items;
        this.audit = audit;
    }

    public java.util.Map<String, Object> balance(long product) {
        return stock.balance(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
    }

    @JdbiTransaction
    public long create(String sku, String name, BigDecimal price, int minimum) {
        Actor.ownerOnly();
        String code = Rules.text(sku.toUpperCase(Locale.ROOT), 40);
        String label = Rules.text(name, 140);
        Rules.require(price.signum() >= 0 && minimum >= 0, "Proverite cenu i minimalnu zalihu.");
        long product = stock.create(code, label, price, minimum);
        audit.log("product", product, "CREATED", code + " / " + label);
        return product;
    }

    @JdbiTransaction
    public void price(long product, int version, BigDecimal price, int minimum) {
        Actor.ownerOnly();
        Rules.require(price.signum() >= 0 && minimum >= 0, "Proverite cenu i minimalnu zalihu.");
        Rules.require(stock.update(product, version, price, minimum) == 1, "Artikal je izmenjen. Osvežite prikaz.");
        audit.log("product", product, "PRICE", price + " RSD / minimum " + minimum);
    }

    @JdbiTransaction
    public void record(long product, Long purchase, UUID key, String kind, int quantity, String reason) {
        Actor.receptionOnly();
        if ("ADJUST".equals(kind)) Actor.ownerOnly();
        Rules.require(("RECEIPT".equals(kind) && quantity > 0) || ("ADJUST".equals(kind) && quantity != 0),
                "Proverite vrstu kretanja i količinu.");
        String note = Rules.text(reason, 250);
        stock.lock(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
        var previous = stock.recorded(key).orElse(null);
        if (previous != null) {
            Rules.require(id(previous, "product_id") == product && id(previous, "quantity") == quantity
                            && java.util.Objects.equals(previous.get("purchase_id"), purchase)
                            && kind.equals(previous.get("kind")) && note.equals(previous.get("reason")),
                    "Prijem ili korekcija su već evidentirani sa drugim podacima.");
            return;
        }
        if (purchase != null) {
            var pending = stock.outstanding(product, purchase).orElseThrow(() -> new rs.radionica.error.BusinessException("Porudžbina je zatvorena ili je već primljena."));
            Rules.require("RECEIPT".equals(kind) && quantity <= id(pending, "remaining"),
                    "Količina je veća od ostatka porudžbine ili vrsta prijema nije ispravna.");
        }
        Rules.require(id(stock.balance(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen.")), "available") + quantity >= 0,
                "Korekcija bi potrošila rezervisanu robu. Proverite rezervacije na nalozima.");
        stock.movement(product, null, purchase, key, kind, quantity, note, Actor.name());
    }

    @JdbiTransaction
    public void purchase(long product, UUID key, String supplier, String reference, java.time.LocalDate expected, int quantity) {
        Actor.receptionOnly();
        String vendor = Rules.text(supplier,120);
        String document = Rules.text(reference,120);
        Rules.require(quantity > 0 && expected != null, "Unesite količinu i očekivani datum isporuke.");
        stock.lock(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
        var saved = stock.purchaseForKey(key).orElse(null);
        if (saved != null) {
            Rules.require(id(saved,"product_id") == product && id(saved,"quantity") == quantity
                            && vendor.equals(saved.get("supplier")) && document.equals(saved.get("reference"))
                            && expected.equals(((java.sql.Date)saved.get("expected")).toLocalDate()),
                    "Ova porudžbina je već zabeležena sa drugim podacima.");
            return;
        }
        stock.purchase(product,key,vendor,document,expected,quantity,Actor.name());
    }

    @JdbiTransaction
    public void closePurchase(long product, long purchase, int remaining, String reason) {
        Actor.receptionOnly();
        stock.lock(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
        Rules.require(id(stock.outstanding(product,purchase).orElseThrow(() -> new rs.radionica.error.BusinessException("Porudžbina je zatvorena ili je već primljena.")), "remaining") == remaining,
                "U međuvremenu je primljen deo robe. Proverite ostatak porudžbine.");
        String note = Rules.text(reason,250);
        stock.closePurchase(purchase);
        audit.log("stock_purchase", purchase, "CLOSED", remaining + " kom / " + note);
    }

    @JdbiTransaction
    public void reserve(long order, int version, long product, int productVersion, int quantity) {
        Actor.receptionOnly();
        var visit = orders.edit(order, version);
        orders.requireMutableItems(visit);
        Rules.require(!Boolean.TRUE.equals(visit.get("storage_only")), "Za prodaju otvorite servisni ili prodajni nalog.");
        stock.lock(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
        var balance = stock.balance(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
        Rules.require(id(balance, "version") == productVersion, "Cena artikla je promenjena. Proverite dogovor sa kupcem.");
        Rules.require(quantity > 0 && quantity <= 999999 && quantity <= id(balance, "available"),
                "Nema dovoljno slobodnih komada za ovu rezervaciju.");
        String description = str(balance, "sku") + " · " + str(balance, "name");
        long item = stock.reserve(order, product, description, quantity, decimal(balance, "price"));
        orders.touch(order);
        audit.log("order", order, "STOCK_RESERVED", description + " × " + quantity + " / stavka #" + item);
    }

    @JdbiTransaction
    public void issueOrReturn(long order, int version, long item, boolean returning, String reason) {
        var visit = orders.edit(order, version);
        orders.requireAssigned(visit);
        orders.requireMutableItems(visit);
        var line = items.orderItem(item, order).orElseThrow(() -> new rs.radionica.error.BusinessException("Stavka naloga nije pronađena."));
        Rules.require(line.get("product_id") != null && "APPROVED".equals(line.get("approval"))
                        && Boolean.valueOf(returning).equals(line.get("done")), "Stavka robe je već obrađena.");
        if (returning) Actor.receptionOnly();
        String note = returning ? Rules.text(reason, 250) : "Izdato po dogovoru";
        long product = id(line, "product_id");
        int quantity = decimal(line, "quantity").intValueExact();
        stock.lock(product).orElseThrow(() -> new rs.radionica.error.BusinessException("Artikal nije pronađen."));
        if (returning) stock.returnItem(item);
        else items.markItemDone(item);
        stock.movement(product, item, null, null, returning ? "RETURN" : "ISSUE", returning ? quantity : -quantity,
                note, Actor.name());
        orders.touch(order);
        audit.log("order", order, returning ? "STOCK_RETURNED" : "STOCK_ISSUED", str(line, "description") + " × " + quantity + " / " + note);
    }
}
