package rs.radionica;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import rs.radionica.orders.OrderService;
import rs.radionica.billing.BillingService;
import rs.radionica.error.BusinessException;
import rs.radionica.shared.Db;
import rs.radionica.storage.StorageService;
import rs.radionica.portal.PortalService;
import rs.radionica.storage.SeasonalService;
import rs.radionica.scheduling.ScheduleService;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real PostgreSQL is needed for transactions, constraints and locking. */
@SpringBootTest(properties = {"app.admin-password=integration-test-password", "app.demo=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class WorkshopIntegrationTest {
    @Container static final PostgreSQLContainer<?> database = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void databaseProperties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", database::getJdbcUrl);
        r.add("spring.datasource.username", database::getUsername);
        r.add("spring.datasource.password", database::getPassword);
    }
    @Autowired Db db;
    @Autowired rs.radionica.shared.transaction.Transactions transactions;
    @Autowired rs.radionica.customers.repository.CustomerRepository customerRepository;
    @Autowired rs.radionica.shared.repository.AuditRepository auditRepository;
    @Autowired OrderService orders;
    @Autowired BillingService billing;
    @Autowired rs.radionica.stock.StockService stock;
    @Autowired rs.radionica.stock.StockRepository stockRepository;

    @Autowired ScheduleService schedule;
    @Autowired StorageService storage;
    @Autowired PortalService portal;
    @Autowired SeasonalService seasonal;
    @Autowired MockMvc mvc;

    private int version(long order) {
        return Math.toIntExact(db.number("SELECT version FROM work_order WHERE id=?", order));
    }

    private long newOrder(Long customer) {
        return orders.create(UUID.randomUUID(), customer, null, "Servis točkova", "", null, null, null);
    }

    private void ready(long order) {
        if (db.number("""
                SELECT (SELECT count(*) FROM order_item WHERE order_id=? AND done)
                     + (SELECT count(*) FROM movement WHERE order_id=?)
                """, order, order) == 0) {
            db.execute("""
                    INSERT INTO order_item(order_id,description,unit,quantity,price,approval,done)
                    VALUES(?,'Besplatni pregled','komad',1,0,'APPROVED',true)
                    """, order);
        }
        orders.state(order, version(order), "READY", null, null, false, "");
    }

    @Test
    @rs.radionica.shared.transaction.JdbiTransaction
    void failedOperationRollsBackChangesAcrossRepositories() throws Exception {
        String name = "Rollback " + UUID.randomUUID();
        long[] id = new long[1];
        var options = WorkshopIntegrationTest.class.getDeclaredMethod("failedOperationRollsBackChangesAcrossRepositories")
                .getAnnotation(rs.radionica.shared.transaction.JdbiTransaction.class);
        assertThrows(IllegalStateException.class, () -> transactions.inTransaction(options, handle -> {
            id[0] = customerRepository.insertCustomer(name, "", "", "");
            auditRepository.append("customer", id[0], "TEST", "rollback", "test");
            throw new IllegalStateException("rollback");
        }));
        assertEquals(0, db.number("SELECT count(*) FROM customer WHERE id=?", id[0]));
        assertEquals(0, db.number("SELECT count(*) FROM audit WHERE entity='customer' AND entity_id=?", id[0]));
    }

    @Test @WithMockUser(username="admin",roles="OWNER")
    void supplierDeliveryReservationCounterSaleAndBankPayment() {
        UUID orderKey = UUID.randomUUID();
        long repeatedOrder = orders.create(orderKey, null, null, "Test točak", "", null, null, null);
        assertEquals(repeatedOrder, orders.create(orderKey, null, null, "Test točak", "", null, null, null));
        assertThrows(BusinessException.class, () -> orders.create(orderKey, null, null, "Drugi posao", "", null, null, null));
        long product = stock.create("P-" + UUID.randomUUID(), "Guma 205/55 R16", new BigDecimal("6000"), 2);
        UUID purchaseKey = UUID.randomUUID();
        var expected = LocalDate.now().plusDays(2);
        stock.purchase(product, purchaseKey, "Dobavljač", "P-12", expected, 4);
        stock.purchase(product, purchaseKey, "Dobavljač", "P-12", expected, 4);
        long purchase = db.number("SELECT id FROM stock_purchase WHERE product_id=?", product);
        long order = newOrder(null);
        assertThrows(BusinessException.class, () -> stock.reserve(order, version(order), product, 0, 1));
        UUID receiptKey = UUID.randomUUID();
        stock.record(product, purchase, receiptKey, "RECEIPT", 3, "Otpremnica 1");
        stock.record(product, purchase, receiptKey, "RECEIPT", 3, "Otpremnica 1");
        assertEquals(1, db.number("SELECT remaining FROM outstanding_purchase WHERE id=?", purchase));
        assertThrows(BusinessException.class, () -> stock.record(product, purchase, UUID.randomUUID(), "RECEIPT", 2, "Previše"));
        stock.closePurchase(product, purchase, 1, "Dobavljač nema preostali komad");
        stock.reserve(order, version(order), product, 0, 2);
        assertEquals(1, db.number("SELECT available FROM stock_balance WHERE id=?", product));
        stock.price(product, 0, new BigDecimal("6400"), 3);
        assertThrows(BusinessException.class, () -> stock.record(product, null, UUID.randomUUID(), "ADJUST", -2, "Popis"));
        long item = db.number("SELECT id FROM order_item WHERE order_id=?", order);
        stock.issueOrReturn(order, version(order), item, false, "");
        assertEquals(1, db.number("SELECT on_hand FROM stock_balance WHERE id=?", product));
        ready(order);
        billing.close(order, version(order), BigDecimal.ZERO, "", null);
        assertEquals(12000, db.number("SELECT total FROM balance WHERE order_id=?", order));
        int displayed = version(order);
        UUID transfer = UUID.randomUUID();
        billing.pay(order, transfer, new BigDecimal("6000"), "TRANSFER", displayed);
        billing.pay(order, transfer, new BigDecimal("6000"), "TRANSFER", displayed);
        assertThrows(BusinessException.class, () -> billing.pay(order, UUID.randomUUID(), new BigDecimal("6000"), "TRANSFER", displayed));
        billing.pay(order, UUID.randomUUID(), new BigDecimal("6000"), "CASH", version(order));
        billing.hand(order, version(order), "Kupac", "");
        assertEquals(0, db.number("SELECT count(*) FROM work_interval WHERE order_id=?", order));
    }

    @Test @WithMockUser(username="admin",roles="OWNER")
    void lastStockIsReservedOnceAndReturnsOrCancellationsReleaseIt() throws Exception {
        long product = stock.create("V-" + UUID.randomUUID(), "Ventil", BigDecimal.TEN, 0);
        stock.record(product, null, UUID.randomUUID(), "RECEIPT", 1, "Otpremnica");
        var gate = new CountDownLatch(1);
        java.util.concurrent.Callable<Boolean> reserveLast = () -> {
            long order = newOrder(null);
            gate.await();
            try {
                asOwner(() -> stock.reserve(order, 0, product, 0, 1));
                return true;
            } catch (BusinessException unavailable) {
                return false;
            }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(reserveLast);
            var second = executor.submit(reserveLast);
            gate.countDown();
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
        long order = db.number("SELECT order_id FROM order_item WHERE product_id=?", product);
        orders.state(order, version(order), "CANCELLED", null, null, false, "Odustao");
        long other = newOrder(null);
        stock.reserve(other, version(other), product, 0, 1);
        long item = db.number("SELECT id FROM order_item WHERE order_id=?", other);
        stock.issueOrReturn(other, version(other), item, false, "");
        stock.issueOrReturn(other, version(other), item, true, "Kupac vratio robu na pultu");
        assertEquals(1, db.number("SELECT available FROM stock_balance WHERE id=?", product));
        assertEquals(0, db.number("SELECT count(*) FROM order_item WHERE order_id=? AND done", other));
    }

    @Test @WithMockUser(username="admin",roles="OWNER")
    void sameVehicleCannotOverlapAcrossBaysAndStoredSetMustMatchPlate() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Vozni park','060123')");
        long first = db.insert("INSERT INTO vehicle(customer_id,registration,description) VALUES(?,'NS-100','Kombi')",customer);
        long second = db.insert("INSERT INTO vehicle(customer_id,registration,description) VALUES(?,'NS-200','Kombi')",customer);
        long bayA = db.insert("INSERT INTO bay(name) VALUES(?)", UUID.randomUUID().toString());
        long bayB = db.insert("INSERT INTO bay(name) VALUES(?)", UUID.randomUUID().toString());
        long workerA = mechanic("m-" + UUID.randomUUID());
        long workerB = mechanic("m-" + UUID.randomUUID());
        long set = storage.create(customer, first, UUID.randomUUID().toString(),4,"Zimske",false,"Komplet");
        storage.receive(set,newOrder(customer),location(4),LocalDate.now().plusMonths(3),BigDecimal.ZERO,"Prijem",UUID.randomUUID());
        var time = nextMonday();
        assertThrows(BusinessException.class, () -> schedule.book(null,customer,second,"Zamena","Poziv",time,30,bayA,workerA,set,"",0));
        long visit = schedule.book(null,customer,first,"Zamena","Poziv",time,30,bayA,workerA,set,"",0);
        assertThrows(BusinessException.class, () -> schedule.book(null,customer,first,"Pregled","Poziv",time.plusMinutes(15),30,bayB,workerB,null,"",0));
        schedule.book(visit,customer,first,"Zamena","Poziv",time,30,bayA,workerA,set,"",0);
        schedule.book(null,customer,first,"Pregled","Poziv",time.plusMinutes(30),30,bayB,workerB,null,"",0);
    }


    @Test @WithMockUser(username="admin", roles="OWNER") void activeAppointmentProtectsItsResourcesFromAnotherOrder() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Zakazan kupac','060123')");
        long bay = db.insert("INSERT INTO bay(name) VALUES(?)", UUID.randomUUID().toString());
        long mechanic = mechanic("m-" + UUID.randomUUID());
        long appointment = db.insert("""
                INSERT INTO appointment(customer_id,description,channel,starts_at,ends_at,bay_id,mechanic_id)
                VALUES(?,'Pregled','Poziv',now()-interval '5 minutes',now()+interval '30 minutes',?,?)
                """, customer, bay, mechanic);
        long walkIn = newOrder(null);
        orders.add(walkIn,version(walkIn),4,BigDecimal.ONE,false);
        prepare(walkIn,mechanic);
        assertThrows(BusinessException.class,
                () -> orders.state(walkIn, version(walkIn), "WORKING", bay, mechanic, false, ""));
        long scheduled = orders.create(UUID.randomUUID(), null, null, "", "", appointment, null, 0);
        orders.add(scheduled,version(scheduled),4,BigDecimal.ONE,false);
        prepare(scheduled,mechanic);
        orders.state(scheduled, version(scheduled), "WORKING", bay, mechanic, false, "");
        long item=db.number("SELECT id FROM order_item WHERE order_id=?",scheduled);
        orders.item(scheduled,version(scheduled),item,"done","");
        assertThrows(BusinessException.class, () -> orders.state(scheduled,version(scheduled),
                "CANCELLED",null,null,false,"Kupac odustao"));
        ready(scheduled);
        billing.close(scheduled,version(scheduled),BigDecimal.ZERO,"",null);
        billing.pay(scheduled,UUID.randomUUID(),(BigDecimal)db.one("SELECT due FROM balance WHERE order_id=?",scheduled).get("due"),"CASH");
        billing.hand(scheduled,version(scheduled),"Kupac","");
        assertEquals("COMPLETED",db.one("SELECT status FROM appointment WHERE id=?",appointment).get("status"));
        // Both exclusion constraints must release the remaining half hour on handover.
        db.insert("""
                INSERT INTO appointment(customer_id,description,channel,starts_at,ends_at,bay_id,mechanic_id)
                VALUES(?,'Sledeća poseta','Poziv',now()+interval '5 minutes',now()+interval '25 minutes',?,?)
                """, customer,bay,mechanic);
        orders.state(walkIn,version(walkIn),"WORKING",bay,mechanic,false,"");
        orders.state(walkIn,version(walkIn),"PAUSED",null,null,true,"Razgovor sa kupcem");
        orders.state(walkIn,version(walkIn),"CANCELLED",null,null,false,"Kupac odustao pre popravke");
        assertEquals(false,orders.lock(walkIn).get("occupies_bay"));
        assertEquals(1,db.number("SELECT count(*) FROM work_interval WHERE order_id=? AND ended_at IS NOT NULL",walkIn));
    }

    private void prepare(long order, long mechanic) {
        orders.assign(order,version(order),mechanic);
        orders.dispatch(order,version(order));
    }

    @Test @WithMockUser(username="admin",roles="OWNER")
    void storageVisitGoesStraightFromCustodyToBilling() {
        long customer=db.insert("INSERT INTO customer(name,phone) VALUES('Hotel','061234')");
        long order=orders.create(UUID.randomUUID(),customer,null,"Prijem zimskih guma","",null,null,null,true);
        long mechanic=db.number("SELECT id FROM app_user WHERE username='admin'");
        assertThrows(BusinessException.class, () -> orders.assign(order,version(order),mechanic));
        assertThrows(BusinessException.class, () -> orders.add(order,version(order),4,BigDecimal.ONE,false));
        storage.receive(tyreSet(customer),order,location(4),LocalDate.now().plusMonths(6),
                BigDecimal.TEN,"Četiri gume",UUID.randomUUID());
        ready(order);
        billing.close(order,version(order),BigDecimal.ZERO,"",null);
        billing.pay(order,UUID.randomUUID(),BigDecimal.TEN,"CASH");
        billing.hand(order,version(order),"Kupac","");
        assertEquals(0,db.number("SELECT count(*) FROM work_interval WHERE order_id=?",order));
    }

    private long location(int capacity) {
        return db.insert("INSERT INTO location(name,capacity) VALUES(?,?)", UUID.randomUUID().toString(), capacity);
    }

    private long tyreSet(long customer) {
        return storage.create(customer, null, UUID.randomUUID().toString(), 4, "Zimske", false, "Četiri gume");
    }


    @Test void seasonalExchangeRollsBackThenCanBeRetriedExactlyOnce() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Test čuvanja','060123456')");
        long order = newOrder(customer);
        long outgoing = tyreSet(customer);
        long incoming = tyreSet(customer);
        long shelf = location(4);
        long otherShelf = location(4);
        long tooSmall = location(2);
        LocalDate due = LocalDate.now().plusMonths(6);
        storage.receive(outgoing, order, shelf, due, BigDecimal.TEN, "Prijem", UUID.randomUUID());
        storage.move(outgoing, order, otherShelf, "Premeštanje", UUID.randomUUID());
        storage.renew(outgoing, order, due.plusMonths(1), BigDecimal.TEN, "Produženje", UUID.randomUUID());

        UUID key = UUID.randomUUID();
        int before = version(order);
        assertThrows(BusinessException.class, () -> storage.exchange(outgoing, incoming, order, tooSmall, due,
                BigDecimal.ONE, "Prijem", "Kupac", key));
        assertEquals(before, version(order));
        assertEquals(otherShelf, db.number("SELECT location_id FROM tyre_set WHERE id=?", outgoing));
        assertEquals(1, db.number("SELECT count(*) FROM storage_period WHERE set_id=? AND ended_at IS NULL", outgoing));
        assertEquals(0, db.number("SELECT count(*) FROM movement WHERE request_key=?", key));

        storage.exchange(outgoing, incoming, order, otherShelf, due, BigDecimal.ONE, "Prijem", "Kupac", key);
        storage.exchange(outgoing, incoming, order, otherShelf, due, BigDecimal.ONE, "Prijem", "Kupac", key);
        assertThrows(BusinessException.class, () -> storage.issue(outgoing, order, "Kupac", key));
        assertThrows(BusinessException.class, () -> storage.exchange(outgoing, incoming, order, otherShelf, due,
                BigDecimal.TEN, "Prijem", "Kupac", key));
        assertEquals(5, db.number("SELECT count(*) FROM movement WHERE order_id=?", order));
        assertEquals(3, db.number("SELECT count(*) FROM order_item WHERE order_id=?", order));
        assertEquals(0, db.number("SELECT count(*) FROM storage_period WHERE set_id=? AND ended_at IS NULL", outgoing));
        assertEquals(1, db.number("SELECT count(*) FROM storage_period WHERE set_id=? AND ended_at IS NULL", incoming));
        assertEquals(otherShelf, db.number("SELECT location_id FROM tyre_set WHERE id=?", incoming));
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void readyOrderRequiresResolvedWorkAndANewBillAfterReopening() {
        long order = newOrder(null);
        long mechanic = db.number("SELECT id FROM app_user WHERE username='admin'");
        orders.add(order, version(order), 4, BigDecimal.ONE, false);
        prepare(order,mechanic);
        orders.state(order, version(order), "WORKING", 1L, mechanic, false, "");
        long original = db.number("SELECT id FROM order_item WHERE order_id=?", order);
        orders.item(order, version(order), original, "done", "");
        ready(order);
        assertThrows(BusinessException.class, () -> orders.add(order, version(order), 4, BigDecimal.ONE, false));
        assertThrows(BusinessException.class, () -> orders.pack(order, version(order), 1));

        // Simulate a READY record saved by the earlier version of the application.
        long extra = db.insert("""
                INSERT INTO order_item(order_id,description,unit,quantity,price,approval)
                VALUES(?,'Dodatna popravka','komad',1,250,'PENDING')
                """, order);
        assertThrows(BusinessException.class, () -> orders.item(order, version(order), extra, "remove", "Ispravka"));
        assertThrows(BusinessException.class, () -> billing.close(order, version(order), BigDecimal.ZERO, "", null));
        db.execute("UPDATE order_item SET approval='REJECTED' WHERE id=?", extra);
        billing.close(order, version(order), BigDecimal.ZERO, "", null);
        UUID firstPayment = UUID.randomUUID();
        billing.pay(order, firstPayment, BigDecimal.valueOf(200), "CASH");
        db.execute("UPDATE order_item SET approval='PENDING' WHERE id=?", extra);
        var unresolved = assertThrows(BusinessException.class, () -> billing.hand(order, version(order), "Kupac", ""));
        assertTrue(unresolved.getMessage().contains("Razrešite dodatne radove"));

        orders.state(order, version(order), "WORKING", 1L, mechanic, false, "Kupac odobrio popravku");
        billing.pay(order, firstPayment, BigDecimal.valueOf(200), "CASH");
        assertThrows(BusinessException.class, () -> billing.pay(order, UUID.randomUUID(), BigDecimal.ONE, "CASH"));
        orders.item(order, version(order), extra, "approve", "Potvrđeno telefonom");
        assertThrows(BusinessException.class, () -> ready(order));
        orders.item(order, version(order), extra, "done", "");
        ready(order);
        var staleBill = assertThrows(BusinessException.class, () -> billing.hand(order, version(order), "Kupac", ""));
        assertTrue(staleBill.getMessage().contains("novi obračun"));
        billing.close(order, version(order), BigDecimal.ZERO, "Dodatna popravka", null);
        assertEquals(1200, db.number("SELECT total FROM bill WHERE order_id=? AND revision=1", order));
        assertEquals(1450, db.number("SELECT total FROM bill WHERE order_id=? AND revision=2", order));
        billing.pay(order, UUID.randomUUID(), BigDecimal.valueOf(1250), "CARD");
        billing.hand(order, version(order), "Kupac", "");
        assertEquals("HANDED", db.one("SELECT status FROM work_order WHERE id=?", order).get("status"));
    }

    @Test void handoverRequiresLatestIssueOfPlannedSetOnThisOrder() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Test predaje','060234567')");
        long otherOrder = newOrder(customer);
        long planned = tyreSet(customer);
        long other = tyreSet(customer);
        long shelf = location(4);
        LocalDate due = LocalDate.now().plusMonths(6);
        storage.receive(planned, otherOrder, shelf, due, BigDecimal.ZERO, "Zimske gume", UUID.randomUUID());
        storage.receive(other, otherOrder, location(4), due, BigDecimal.ZERO, "Letnje gume", UUID.randomUUID());
        long appointment = db.insert("""
                INSERT INTO appointment(customer_id,description,channel,starts_at,ends_at,bay_id,mechanic_id,set_id)
                VALUES(?,'Zamena','Poziv',now(),now()+interval '1 hour',1,(SELECT id FROM app_user WHERE username='admin'),?)
                """, customer, planned);
        long order = orders.create(UUID.randomUUID(), null, null, "", "", appointment, null, 0);
        ready(order);
        assertThrows(BusinessException.class, () -> storage.renew(planned, order, due.plusMonths(1),
                BigDecimal.TEN, "Produženje na završenom nalogu", UUID.randomUUID()));
        billing.close(order, version(order), BigDecimal.ZERO, "", null);
        storage.issue(other, order, "Kupac", UUID.randomUUID());
        long freeShelf = location(4);
        assertThrows(BusinessException.class, () -> storage.receive(other, order, freeShelf, due, BigDecimal.TEN,
                "Novi prijem na završenom nalogu", UUID.randomUUID()));
        assertThrows(BusinessException.class, () -> billing.hand(order, version(order), "Kupac", ""));
        assertThrows(BusinessException.class, () -> storage.issue(planned, otherOrder, "Kupac", UUID.randomUUID()));
        assertThrows(BusinessException.class, () -> billing.hand(order, version(order), "Kupac", ""));

        storage.issue(planned, order, "Kupac", UUID.randomUUID());
        storage.receive(planned, otherOrder, shelf, due, BigDecimal.ZERO, "Vraćen pre predaje", UUID.randomUUID());
        assertThrows(BusinessException.class, () -> billing.hand(order, version(order), "Kupac", ""));
        storage.issue(planned, order, "Kupac", UUID.randomUUID());
        billing.hand(order, version(order), "Kupac", "");
        long proof = db.number("SELECT handed_issue_id FROM work_order WHERE id=?", order);
        storage.receive(planned, otherOrder, shelf, due, BigDecimal.ZERO, "Sledeća sezona", UUID.randomUUID());
        assertEquals(proof, db.number("SELECT issue_movement_id FROM planned_issue WHERE order_id=? AND issued", order));
        assertEquals(0, db.number("SELECT count(*) FROM active_set_reservation WHERE set_id=?", planned));
    }

    private static final String PASSWORD = "integration-test-password";

    private long mechanic(String username) {
        return db.insert("""
                INSERT INTO app_user(username,display_name,password_hash,role)
                SELECT ?, 'Test majstor', password_hash, 'MECHANIC' FROM app_user WHERE username='admin'
                """, username);
    }

    private static LocalDateTime nextMonday() {
        return LocalDate.now(ScheduleService.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(10, 0);
    }

    private long book(Long appointment, long customer, long set, long mechanic, LocalDateTime start, int version) {
        return schedule.book(appointment, customer, null, "Zamena", "Poziv", start, 30, 1,
                mechanic, set, "Pozvati pre preuzimanja", version);
    }

    @Test void onlyOneConcurrentVisitCanReserveAStoredSet() throws Exception {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Rezervacija','060123')");
        long set = tyreSet(customer);
        long stockOrder = newOrder(customer);
        storage.receive(set, stockOrder, location(4), nextMonday().toLocalDate(), BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        long mechanic = mechanic(UUID.randomUUID().toString());
        var start = nextMonday();
        var gate = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var bookings = java.util.stream.Stream.of(start, start.plusHours(1)).map(slot -> workers.submit(() -> {
                gate.await();
                return book(null, customer, set, mechanic, slot, 0);
            })).toList();
            gate.countDown();
            int successes = 0;
            for (var booking : bookings) {
                try {
                    booking.get(10, TimeUnit.SECONDS);
                    successes++;
                } catch (ExecutionException e) {
                    assertInstanceOf(BusinessException.class, e.getCause());
                    assertTrue(e.getCause().getMessage().contains("rezervisan"));
                }
            }
            assertEquals(1, successes);
        }
        assertThrows(BusinessException.class, () -> storage.issue(set, stockOrder, "Kupac", UUID.randomUUID()));
        long reserved = db.number("SELECT appointment_id FROM active_set_reservation WHERE set_id=?", set);
        schedule.cancel(reserved, 0, "CANCELLED", "Kupac otkazao");
        storage.issue(set, stockOrder, "Kupac", UUID.randomUUID());
    }

    @Test void staleCancellationAndCheckInCannotChangeARescheduledVisit() throws Exception {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Pomeranje','060456')");
        long set = tyreSet(customer);
        storage.receive(set, newOrder(customer), location(4), nextMonday().toLocalDate(), BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        long mechanic = mechanic(UUID.randomUUID().toString());
        var start = nextMonday().plusWeeks(1);
        long appointment = book(null, customer, set, mechanic, start, 0);
        book(appointment, customer, set, mechanic, start.plusHours(1), 0);
        var session = login("admin");
        mvc.perform(post("/schedule/{id}/cancel", appointment).session(session).with(csrf())
                        .param("version", "0").param("status", "CANCELLED").param("reason", "Otkazano"))
                .andExpect(status().isConflict());
        mvc.perform(post("/orders/create").session(session).with(csrf()).param("appointment", Long.toString(appointment))
                        .param("requestKey", UUID.randomUUID().toString()).param("version", "0"))
                .andExpect(status().isConflict());
        assertEquals("BOOKED", db.one("SELECT status FROM appointment WHERE id=?", appointment).get("status"));
        long order = orders.create(UUID.randomUUID(), null, null, "", "", appointment, null, 1);
        assertEquals("Pozvati pre preuzimanja", orders.lock(order).get("note"));
        assertThrows(BusinessException.class, () -> book(null, customer, set, mechanic, start.plusHours(2), 0));
        mvc.perform(post("/orders/{id}/state", order).session(session).with(csrf())
                        .param("version", "0").param("next", "CANCELLED").param("reason", "Odustao pre rada"))
                .andExpect(status().is3xxRedirection());
        assertTrue(book(null, customer, set, mechanic, start.plusHours(1), 0) > 0);
    }

    @Test @WithMockUser(username="admin", roles="OWNER") void blocksApplyToStartsAndResumesAndStatusChangesPreserveNotes() {
        long bay = db.insert("INSERT INTO bay(name) VALUES(?)", UUID.randomUUID().toString());
        long mechanic = mechanic(UUID.randomUUID().toString());
        long order = newOrder(null);
        orders.note(order, version(order), "Ostaviti ključ na prijemu", 7);
        orders.add(order, version(order), 4, BigDecimal.ONE, false);
        prepare(order,mechanic);
        var now = LocalDateTime.now(ScheduleService.ZONE);
        schedule.block(bay, null, now.minusHours(1), now.plusHours(2), "Kvar");
        assertThrows(BusinessException.class, () -> orders.state(order, version(order), "WORKING", bay, mechanic, false, ""));
        assertEquals(0, db.number("SELECT count(*) FROM work_interval WHERE order_id=?", order));
        db.execute("UPDATE resource_block SET ends_at=now() WHERE bay_id=?", bay);
        orders.state(order, version(order), "WORKING", bay, mechanic, false, "");
        assertThrows(BusinessException.class, () -> schedule.block(null, mechanic, now.minusHours(1), now.plusHours(1), "Odsustvo"));
        orders.item(order,version(order),db.number("SELECT id FROM order_item WHERE order_id=?",order),"done","");
        orders.state(order, version(order), "PAUSED", null, null, true, "Čeka deo");
        assertThrows(BusinessException.class, () -> schedule.block(bay, null, now.minusHours(1), now.plusHours(1), "Kvar"));
        schedule.block(null, mechanic, now.minusHours(1), now.plusHours(1), "Odsustvo");
        assertThrows(BusinessException.class, () -> orders.state(order, version(order), "WORKING", bay, mechanic, false, ""));
        ready(order);
        assertEquals("Ostaviti ključ na prijemu", orders.lock(order).get("note"));
        assertEquals(1, db.number("SELECT count(*) FROM audit WHERE entity='order' AND entity_id=? AND detail='Čeka deo'", order));
    }

    @Test void addingAPackageIsAllOrNothing() {
        long order = newOrder(null);
        long pack = db.insert("INSERT INTO package(name) VALUES('Test paket')");
        assertThrows(BusinessException.class, () -> orders.pack(order, version(order), pack));
        long service = db.insert("INSERT INTO service(name,unit,price,minutes,active) VALUES('Test','komad',20,5,false)");
        db.execute("INSERT INTO package_item VALUES(?,1,1),(?,?,2)", pack, pack, service);
        assertThrows(BusinessException.class, () -> orders.pack(order, version(order), pack));
        assertEquals(0, version(order));
        assertEquals(0, db.number("SELECT count(*) FROM order_item WHERE order_id=?", order));
        assertEquals(0, db.number("SELECT count(*) FROM audit WHERE entity='order' AND entity_id=? AND action='PACKAGE'", order));
        db.execute("UPDATE service SET active=true WHERE id=?", service);
        orders.pack(order, version(order), pack);
        assertThrows(BusinessException.class, () -> orders.pack(order, version(order), pack));
        assertEquals(2, db.number("SELECT count(*) FROM order_item WHERE order_id=?", order));
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void paymentAndReversalRetriesMustMatchTheRecordedEvent() {
        long order = newOrder(null);
        ready(order);
        billing.close(order, version(order), BigDecimal.ZERO, "", null);
        billing.close(order, version(order), BigDecimal.ZERO, "Dogovorena cena", BigDecimal.TEN);
        UUID key = UUID.randomUUID();
        billing.pay(order, key, BigDecimal.TEN, "CASH");
        billing.pay(order, key, new BigDecimal("10.00"), "CASH");
        assertThrows(BusinessException.class, () -> billing.pay(order, key, BigDecimal.ONE, "CASH"));
        assertThrows(BusinessException.class, () -> billing.pay(order, key, BigDecimal.TEN, "CARD"));
        long other = newOrder(null);
        assertThrows(BusinessException.class, () -> billing.pay(other, key, BigDecimal.TEN, "CASH"));
        long payment = db.number("SELECT id FROM payment WHERE request_key=?", key);
        UUID correction = UUID.randomUUID();
        billing.reverse(payment, correction, BigDecimal.ONE, "REFUND", "Razlika");
        billing.reverse(payment, correction, BigDecimal.ONE, "REFUND", "Razlika");
        assertThrows(BusinessException.class, () -> billing.reverse(payment, correction, BigDecimal.ONE, "VOID", "Razlika"));
        assertThrows(BusinessException.class, () -> billing.reverse(payment, key, BigDecimal.ONE, "REFUND", "Razlika"));
        assertEquals(2, db.number("SELECT count(*) FROM payment WHERE order_id=?", order));
        assertEquals(9, db.number("SELECT paid FROM balance WHERE order_id=?", order));
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void archiveSetCanBeReversedAndProtectsStoredOrReservedTyres() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Arhiva','060123')");
        long set = tyreSet(customer), order = newOrder(customer), shelf = location(4);
        storage.archive(set, 0, false);
        assertEquals(0, db.number("SELECT count(*) FROM tyre_set WHERE id=? AND active", set));
        assertThrows(BusinessException.class, () -> storage.receive(set, order, shelf,
                LocalDate.now().plusMonths(6), BigDecimal.ZERO, "Prijem", UUID.randomUUID()));
        assertThrows(BusinessException.class, () -> storage.archive(set, 0, true));
        storage.archive(set, 1, true);
        storage.receive(set, order, shelf, LocalDate.now().plusMonths(6), BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        int storedVersion = Math.toIntExact(db.number("SELECT version FROM tyre_set WHERE id=?", set));
        assertThrows(BusinessException.class, () -> storage.archive(set, storedVersion, false));
        long mechanic = mechanic("archive-" + UUID.randomUUID());
        book(null, customer, set, mechanic, nextMonday(), 0);
        assertThrows(BusinessException.class, () -> storage.issue(set, order, "Kupac", UUID.randomUUID()));
        assertThrows(BusinessException.class, () -> storage.archive(set, storedVersion, false));
    }



    @Test void movingSplitSetReusesItsOwnOccupiedCapacity() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Premeštanje','060123')");
        long otherCustomer = db.insert("INSERT INTO customer(name,phone) VALUES('Drugi','060456')");
        long set = tyreSet(customer);
        long other = db.insert("INSERT INTO tyre_set(customer_id,label,quantity,season,rims,details) VALUES(?,?,2,'Zimske',false,'Opis')", otherCustomer, UUID.randomUUID().toString());
        long first = location(4), second = location(4), order = newOrder(customer);
        LocalDate due = LocalDate.now().plusMonths(6);
        storage.receive(other, newOrder(otherCustomer), first, due, BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        storage.receive(set, order, first, java.util.Map.of(second, 2), due, BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        storage.move(set, order, second, java.util.Map.of(first, 2), "Provera raspodele", UUID.randomUUID());
        assertEquals(2, db.number("SELECT quantity FROM set_location WHERE set_id=? AND location_id=?", set, first));
        assertEquals(2, db.number("SELECT quantity FROM set_location WHERE set_id=? AND location_id=?", set, second));
        assertEquals(4, db.number("SELECT sum(quantity) FROM set_location WHERE location_id=?", first));
    }

    @Test void splitSetKeepsOneChargeAndTracksEveryLocation() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Raspodela','060123')");
        long set = tyreSet(customer);
        long order = newOrder(customer);
        long first = location(2), second = location(2), tooSmall = location(1);
        LocalDate due = LocalDate.now().plusMonths(6);
        UUID key = UUID.randomUUID();

        storage.receive(set, order, first, java.util.Map.of(second, 2), due, BigDecimal.TEN, "Prijem", key);
        storage.receive(set, order, first, java.util.Map.of(second, 2), due, BigDecimal.TEN, "Prijem", key);
        assertEquals(2, db.number("SELECT count(*) FROM set_location WHERE set_id=?", set));
        assertEquals(4, db.number("SELECT sum(quantity) FROM set_location WHERE set_id=?", set));
        assertEquals(1, db.number("SELECT count(*) FROM order_item WHERE order_id=?", order));
        assertThrows(BusinessException.class, () -> storage.move(set, order, first,
                java.util.Map.of(tooSmall, 2), "Premeštanje", UUID.randomUUID()));
        assertEquals(2, db.number("SELECT count(*) FROM set_location WHERE set_id=?", set));
        long target = location(4);
        storage.move(set, order, target, "Premeštanje", UUID.randomUUID());
        assertEquals(4, db.number("SELECT quantity FROM set_location WHERE set_id=? AND location_id=?", set, target));
        storage.issue(set, order, "Kupac", UUID.randomUUID());
        assertEquals(0, db.number("SELECT count(*) FROM set_location WHERE set_id=?", set));
        assertEquals(3, db.number("SELECT count(*) FROM movement WHERE set_id=? AND locations<>''", set));
    }



    @Test void orderShowsOnlyItsCustomersSets() throws Exception {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Kupac','060123')");
        long otherCustomer = db.insert("INSERT INTO customer(name,phone) VALUES('Drugi kupac','060456')");
        String ownLabel = "sopstveni-" + UUID.randomUUID();
        String otherLabel = "tudji-" + UUID.randomUUID();
        db.insert("INSERT INTO tyre_set(customer_id,label,quantity,season,rims,details) VALUES(?,?,4,'Zimske',false,'Opis')", customer, ownLabel);
        long otherSet = db.insert("INSERT INTO tyre_set(customer_id,label,quantity,season,rims,details) VALUES(?,?,4,'Letnje',false,'Opis')", otherCustomer, otherLabel);
        long order = newOrder(customer);

        mvc.perform(get("/orders/{id}", order).session(login("admin")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ownLabel)))
                .andExpect(content().string(not(containsString(otherLabel))));
        assertThrows(BusinessException.class, () -> storage.receive(otherSet, order, location(4),
                LocalDate.now().plusMonths(6), BigDecimal.ZERO, "Prijem", UUID.randomUUID()));
    }

    @Test void orderHistoryShowsFinancialDetailsOnlyToReceptionAndOwner() throws Exception {
        long order = newOrder(null);
        db.execute("""
                INSERT INTO audit(entity,entity_id,action,detail,actor)
                VALUES('order',?,'NOTE','Zapis za radionicu','admin'),('order',?,'BILL','Privatni iznos','admin'),
                      ('order',?,'PAYMENT','Privatna uplata','admin'),('order',?,'REFUND','Privatni povraćaj','admin'),
                      ('order',?,'VOID','Privatni storno','admin'),('order',?,'HANDED','Privatni razlog za dug','admin')
                """, order, order, order, order, order, order);
        String username = UUID.randomUUID().toString();
        long assignedMechanic = mechanic(username);
        db.execute("UPDATE work_order SET mechanic_id=?,dispatched=true WHERE id=?", assignedMechanic, order);
        mvc.perform(get("/orders/{id}", order).session(login(username)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Zapis za radionicu")))
                .andExpect(content().string(not(containsString("Privatn"))))
                .andExpect(model().attributeDoesNotExist("bills", "payments"));
        db.execute("UPDATE app_user SET role='RECEPTION' WHERE username=?", username);
        for (String authorized : java.util.List.of(username, "admin")) {
            mvc.perform(get("/orders/{id}", order).session(login(authorized))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Privatna uplata")))
                    .andExpect(content().string(containsString("Privatni razlog za dug")));
        }
    }

    private MockHttpSession login(String username) throws Exception {
        var result = mvc.perform(post("/login").param("username", username).param("password", PASSWORD).with(csrf()))
                .andExpect(redirectedUrl("/")).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private void asOwner(Runnable action) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "admin", "test", java.util.List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
        SecurityContextHolder.setContext(context);
        try {
            action.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test void receptionAssignsWorkAndOnlyAssignedMechanicCanPerformIt() throws Exception {
        String firstName = "m-" + UUID.randomUUID();
        String secondName = "m-" + UUID.randomUUID();
        long first = mechanic(firstName);
        long second = mechanic(secondName);
        long order = newOrder(null);
        orders.add(order, version(order), 4, BigDecimal.ONE, false);
        long item = db.number("SELECT id FROM order_item WHERE order_id=?", order);
        var admin = login("admin");
        var firstSession = login(firstName);
        var secondSession = login(secondName);
        mvc.perform(post("/orders/{id}/assign", order).session(admin).with(csrf())
                        .param("version", Integer.toString(version(order))).param("mechanic", Long.toString(first)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/orders/{id}/state", order).session(firstSession).with(csrf())
                        .param("version", Integer.toString(version(order))).param("next","WORKING")
                        .param("bay","1").param("mechanic",Long.toString(first)))
                .andExpect(status().isConflict());
        mvc.perform(post("/orders/{id}/dispatch", order).session(admin).with(csrf())
                        .param("version", Integer.toString(version(order))))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/orders/{id}", order).session(firstSession)).andExpect(status().isOk());
        mvc.perform(get("/orders/{id}", order).session(secondSession)).andExpect(status().isForbidden());
        mvc.perform(get("/orders").session(secondSession).param("q", Long.toString(order)))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("Servis točkova"))));
        mvc.perform(get("/orders/{id}", order).session(admin)).andExpect(status().isOk());
        mvc.perform(get("/").session(firstSession)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Moji dodeljeni poslovi")))
                .andExpect(content().string(containsString("Servis točkova")));
        mvc.perform(post("/orders/{id}/state", order).session(secondSession).with(csrf())
                        .param("version", Integer.toString(version(order))).param("next", "WORKING")
                        .param("bay", "1").param("mechanic", Long.toString(second)))
                .andExpect(status().isConflict());
        mvc.perform(post("/orders/{id}/state", order).session(firstSession).with(csrf())
                        .param("version", Integer.toString(version(order))).param("next", "WORKING")
                        .param("bay", "1").param("mechanic", Long.toString(first)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/orders/{id}/item", order).session(secondSession).with(csrf())
                        .param("version", Integer.toString(version(order))).param("item", Long.toString(item))
                        .param("action", "done"))
                .andExpect(status().isConflict());
        mvc.perform(post("/orders/{id}/item", order).session(firstSession).with(csrf()
                        ).param("version", Integer.toString(version(order))).param("item", Long.toString(item))
                        .param("action", "done"))
                .andExpect(status().is3xxRedirection());
    }

    @Test void mechanicsCanOnlyAccessSetsLinkedToAssignedOpenOrders() throws Exception {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Kupac pristup','060123456')");
        long linkedSet = tyreSet(customer);
        long unrelatedSet = tyreSet(customer);
        long order = newOrder(customer);
        asOwner(() -> {
            storage.receive(linkedSet, order, location(4), LocalDate.now().plusMonths(6), BigDecimal.ZERO,
                    "Prijem", UUID.randomUUID());
            orders.add(order, version(order), 4, BigDecimal.ONE, false);
        });
        String firstName = "m-" + UUID.randomUUID();
        String secondName = "m-" + UUID.randomUUID();
        long first = mechanic(firstName);
        mechanic(secondName);
        asOwner(() -> {
            orders.assign(order, version(order), first);
            orders.dispatch(order, version(order));
        });
        var assigned = login(firstName);
        var other = login(secondName);
        long movement = db.number("SELECT id FROM movement WHERE set_id=? AND order_id=?", linkedSet, order);

        mvc.perform(get("/storage/{id}", linkedSet).session(assigned)).andExpect(status().isOk());
        mvc.perform(get("/storage/{id}", linkedSet).session(other)).andExpect(status().isForbidden());
        mvc.perform(get("/storage/{id}", unrelatedSet).session(assigned)).andExpect(status().isForbidden());
        mvc.perform(get("/print/movement/{id}", movement).session(other)).andExpect(status().isForbidden());
        mvc.perform(post("/storage/{id}/detail", unrelatedSet).session(assigned).with(csrf())
                        .param("position", "1").param("brand", "Test"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/storage/{id}", unrelatedSet).session(login("admin"))).andExpect(status().isOk());
    }

    @Test void onlyOneCustomerCanBookTheLastSlot() throws Exception {
        long first = db.insert("INSERT INTO customer(name,phone) VALUES('Portal A','061111')");
        long second = db.insert("INSERT INTO customer(name,phone) VALUES('Portal B','061222')");
        long worker = mechanic("m-" + UUID.randomUUID());
        var time = nextMonday().plusWeeks(20);
        db.execute("""
                INSERT INTO resource_block(mechanic_id,starts_at,ends_at,reason)
                SELECT id,?,?, 'Test termina' FROM app_user WHERE active AND role IN ('MECHANIC','OWNER') AND id<>?
                """,time.atZone(ScheduleService.ZONE).toOffsetDateTime(),
                time.plusMinutes(30).atZone(ScheduleService.ZONE).toOffsetDateTime(),worker);
        assertTrue(portal.availability(first,1,1,time.toLocalDate(),null,null).days().get(time.toLocalDate()).contains(time));
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = java.util.stream.Stream.of(first,second).map(customer -> pool.submit(() -> {
                gate.await();
                try {
                    portal.book(UUID.randomUUID(),customer,1,1,null,null,time,30,"");
                    return true;
                } catch (BusinessException unavailable) {
                    return false;
                }
            })).toList();
            gate.countDown();
            assertNotEquals(results.get(0).get(10,TimeUnit.SECONDS),results.get(1).get(10,TimeUnit.SECONDS));
        }
        assertEquals(1,db.number("SELECT count(*) FROM appointment WHERE mechanic_id=? AND status='BOOKED'",worker));
        var remaining = portal.availability(second,1,1,time.toLocalDate(),null,null).days().get(time.toLocalDate());
        assertFalse(remaining.contains(time));
        assertTrue(remaining.contains(time.plusMinutes(30)));
    }

    @Test void customerPortalSeparatesAccountsAndMakesBookingsRepeatable() throws Exception {
        long first = db.insert("INSERT INTO customer(name,phone) VALUES('Portal first','060111')");
        long second = db.insert("INSERT INTO customer(name,phone) VALUES('Portal second','060222')");
        long firstVehicle = db.insert("INSERT INTO vehicle(customer_id,registration,description) VALUES(?,'FIRST-123','Prvo vozilo')", first);
        long secondVehicle = db.insert("INSERT INTO vehicle(customer_id,registration,description) VALUES(?,'SECOND-123','Drugo vozilo')", second);
        String firstLogin = "p" + UUID.randomUUID().toString().replace("-", "");
        String secondLogin = "p" + UUID.randomUUID().toString().replace("-", "");
        var admin = login("admin");
        mvc.perform(post("/customers/portal-account").session(admin).with(csrf())
                        .param("customer", Long.toString(first)).param("username", firstLogin).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/customers/portal-account").session(admin).with(csrf())
                        .param("customer", Long.toString(second)).param("username", secondLogin).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection());
        var firstSession = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                        .param("username", "kupac:" + firstLogin).param("password", PASSWORD))
                .andExpect(redirectedUrl("/portal")).andReturn().getRequest().getSession(false);
        mvc.perform(get("/portal").session(firstSession)).andExpect(status().isOk())
                .andExpect(content().string(containsString("FIRST-123")))
                .andExpect(content().string(not(containsString("SECOND-123"))));
        mvc.perform(get("/customers/" + second).session(firstSession)).andExpect(status().isForbidden());
        UUID key = UUID.randomUUID();
        String start = nextMonday().plusWeeks(3).toString();
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/portal/appointments").session(firstSession).with(csrf())
                            .param("service","1").param("quantity","1").param("minutes","30")
                            .param("requestKey", key.toString()).param("vehicle", Long.toString(firstVehicle))
                            .param("start", start).param("description", "Zamena"))
                    .andExpect(redirectedUrl("/portal"));
        }
        assertEquals(1, db.number("SELECT count(*) FROM appointment WHERE portal_booking_key=? AND status='BOOKED'", key));
        long booked = db.number("SELECT id FROM appointment WHERE portal_booking_key=?", key);
        mvc.perform(post("/portal/appointments").session(firstSession).with(csrf())
                        .param("service","1").param("quantity","1").param("minutes","30")
                        .param("requestKey", UUID.randomUUID().toString()).param("vehicle", Long.toString(secondVehicle))
                        .param("start", start).param("description", "Zamena"))
                .andExpect(status().isConflict());
        assertThrows(BusinessException.class, () -> portal.cancelBooking(second, booked, 0));
        mvc.perform(post("/portal/appointments/{id}/cancel",booked).session(firstSession).with(csrf()).param("version","0"))
                .andExpect(redirectedUrl("/portal"));
        assertEquals("CANCELLED",db.one("SELECT status FROM appointment WHERE id=?",booked).get("status"));
        long order = newOrder(first);
        orders.add(order, version(order), 4, BigDecimal.ONE, true);
        long item = db.number("SELECT id FROM order_item WHERE order_id=?", order);
        mvc.perform(get("/portal/orders/{id}", order).session(firstSession)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Predloženi dodatni radovi")));
        mvc.perform(post("/portal/orders/{id}/decision", order).session(firstSession).with(csrf())
                        .param("version", Integer.toString(version(order))).param("item", Long.toString(item))
                        .param("approved", "true"))
                .andExpect(redirectedUrl("/portal/orders/" + order));
        assertEquals("APPROVED", db.one("SELECT approval FROM order_item WHERE id=?", item).get("approval"));
        long otherOrder = newOrder(second);
        mvc.perform(get("/portal/orders/{id}", otherOrder).session(firstSession)).andExpect(status().isNotFound());
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void repeatedSeasonalRenewalReturnsPreviouslyCreatedOrder() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Sezonski kupac','060123')");
        long set = tyreSet(customer);
        LocalDate oldDue = LocalDate.now(ScheduleService.ZONE).plusDays(7);
        storage.receive(set, newOrder(customer), location(4), oldDue, BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        long period = db.number("SELECT id FROM storage_period WHERE set_id=? AND ended_at IS NULL", set);
        UUID key = UUID.randomUUID();
        LocalDate newDue = oldDue.plusMonths(6);
        long order = seasonal.renew(period, 0, newDue, BigDecimal.TEN, "Dogovor", key);
        assertEquals(order, seasonal.renew(period, 0, newDue, BigDecimal.TEN, "Dogovor", key));
        assertThrows(BusinessException.class, () -> seasonal.renew(period, 0, newDue, BigDecimal.ONE, "Dogovor", key));
        assertEquals(1, db.number("SELECT count(*) FROM movement WHERE request_key=?", key));
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void seasonalCallingCanBeStoppedAndResumed() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Kupac poziv','060123')");
        long set = tyreSet(customer);
        storage.receive(set, newOrder(customer), location(4), LocalDate.now(ScheduleService.ZONE).plusDays(7),
                BigDecimal.ZERO, "Prijem", UUID.randomUUID());
        long period = db.number("SELECT id FROM storage_period WHERE set_id=? AND ended_at IS NULL", set);
        seasonal.stopCalling(period, 0, "Kupac će se sam javiti");
        assertEquals(0, db.number("SELECT count(*) FROM call_candidate WHERE period_id=?", period));
        seasonal.resumeCalling(period);
        assertEquals(1, db.number("SELECT count(*) FROM call_candidate WHERE period_id=?", period));
    }


    @Test void renamingAReceptionistPreservesDraftOwnership() throws Exception {
        String name = UUID.randomUUID().toString();
        long original = mechanic(name);
        db.execute("UPDATE app_user SET role='RECEPTION' WHERE id=?", original);
        mvc.perform(post("/drafts/save").session(login(name)).with(csrf()).param("body", "Besplatan pregled u petak"))
                .andExpect(redirectedUrl("/orders/new"));
        long draft = db.number("SELECT id FROM draft WHERE user_id=?", original);
        String renamed = name + "-novi";
        mvc.perform(post("/settings/user").session(login("admin")).with(csrf()).param("id", Long.toString(original))
                        .param("username", renamed).param("name", "Prijem").param("role", "RECEPTION").param("active", "on"))
                .andExpect(redirectedUrl("/settings"));
        mechanic(name);
        db.execute("UPDATE app_user SET role='RECEPTION' WHERE username=?", name);
        var other = login(name);
        mvc.perform(get("/orders/new").session(other)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Besplatan pregled u petak"))));
        mvc.perform(post("/drafts/delete").session(other).with(csrf()).param("id", Long.toString(draft)))
                .andExpect(redirectedUrl("/orders/new"));
        mvc.perform(get("/orders/new").session(login(renamed))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Besplatan pregled u petak")));
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void deferredPaymentRequiresContactDetailsAndLongValidSnapshotsFit() {
        long customer = db.insert("INSERT INTO customer(name) VALUES(?)", "K".repeat(150));
        long order = newOrder(customer);
        ready(order);
        billing.close(order, version(order), BigDecimal.ZERO, "", null);
        billing.close(order, version(order), BigDecimal.ZERO, "Korekcija", BigDecimal.TEN);
        assertThrows(BusinessException.class, () -> billing.hand(order, version(order), "Kupac", "Kasnija uplata"));
        db.execute("UPDATE customer SET phone=?,email=? WHERE id=?", "1".repeat(80), "a".repeat(140)+"@test.rs", customer);
        billing.hand(order, version(order), "Kupac", "Dogovorena kasnija uplata");
        assertEquals(Boolean.TRUE, orders.lock(order).get("has_contact"));
        long vehicle = db.insert("INSERT INTO vehicle(customer_id,registration,description) VALUES(?,?,'Vozilo')",
                customer, "R".repeat(40));
        long next = orders.create(UUID.randomUUID(), customer, vehicle, "A".repeat(250), "", null, null, null);
        assertTrue(orders.lock(next).get("contact").toString().length() > 250);
        ready(next);
        billing.close(next, version(next), BigDecimal.ZERO, "", null);
        billing.close(next, version(next), BigDecimal.ZERO, "Korekcija", BigDecimal.TEN);
        billing.hand(next, version(next), "Kupac", "Doplata u petak");
    }

    private void billAt(long order, int revision, int total, String instant) {
        db.execute("""
                INSERT INTO bill(order_id,revision,subtotal,discount,total,reason,actor,snapshot,created_at)
                VALUES(?,?,?,0,?,'Test','admin','Test',cast(? AS timestamptz))
                """, order, revision, total, total, instant);
    }

    private BigDecimal reportTotal(MockHttpSession session, String from, String to) throws Exception {
        var result = mvc.perform(get("/reports").session(session).param("from", from).param("to", to))
                .andExpect(status().isOk()).andExpect(view().name("reports")).andReturn();
        return (BigDecimal) result.getModelAndView().getModel().get("billed");
    }

    @Test void monthlyReportBooksOnlyTheChangeOnTheLocalCorrectionDate() throws Exception {
        long first = newOrder(null);
        long second = newOrder(null);
        billAt(first, 1, 1000, "2001-11-15T11:00:00Z");
        billAt(second, 1, 500, "2001-11-20T11:00:00Z");
        billAt(first, 2, 700, "2001-11-30T23:15:00Z"); // December 1 in Belgrade
        billAt(first, 3, 750, "2001-12-20T11:00:00Z");
        var session = login("admin");
        assertEquals(0, BigDecimal.valueOf(1500).compareTo(reportTotal(session, "2001-11-01", "2001-11-30")));
        assertEquals(0, BigDecimal.valueOf(-250).compareTo(reportTotal(session, "2001-12-01", "2001-12-31")));
        assertEquals(0, BigDecimal.valueOf(1250).compareTo(reportTotal(session, "2001-11-01", "2001-12-31")));
    }

    @Test void roleChangeAndDeactivationAffectExistingSessions() throws Exception {
        var admin = login("admin");
        String username = "radnik-" + UUID.randomUUID();
        mvc.perform(post("/settings/user").session(admin).with(csrf())
                        .param("username", username).param("name", "Test").param("role", "OWNER")
                        .param("password", PASSWORD).param("active", "on"))
                .andExpect(redirectedUrl("/settings"));
        var oldSession = login(username);
        String id = Long.toString(db.number("SELECT id FROM app_user WHERE username=?", username));
        mvc.perform(post("/settings/user").session(admin).with(csrf()).param("id", id)
                        .param("username", username).param("name", "Test").param("role", "MECHANIC")
                        .param("password", "").param("active", "on"))
                .andExpect(redirectedUrl("/settings"));
        mvc.perform(post("/settings/user").session(oldSession).with(csrf()).param("id", id)
                        .param("username", username).param("name", "Test").param("role", "OWNER")
                        .param("password", "").param("active", "on"))
                .andExpect(redirectedUrl("/login?accessChanged"));
        assertEquals("MECHANIC", db.one("SELECT role FROM app_user WHERE username=?", username).get("role"));

        var mechanic = login(username);
        mvc.perform(get("/settings").session(mechanic)).andExpect(status().isForbidden());
        mvc.perform(post("/settings/user").session(admin).with(csrf()).param("id", id)
                        .param("username", username).param("name", "Test").param("role", "MECHANIC")
                        .param("password", ""))
                .andExpect(redirectedUrl("/settings"));
        mvc.perform(get("/orders").session(mechanic)).andExpect(redirectedUrl("/login?accessChanged"));
        mvc.perform(post("/login").with(csrf()).param("username", username).param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void ledgerRejectsCrossOrderAndExcessiveConcurrentReversals() throws Exception {
        long first = newOrder(null);
        long second = newOrder(null);
        long payment = db.insert("""
                INSERT INTO payment(request_key,order_id,kind,amount,method,reason,actor)
                VALUES(?,?,'PAYMENT',100,'CASH','Uplata','admin')
                """, UUID.randomUUID(), first);
        assertThrows(Exception.class, () -> db.execute("""
                INSERT INTO payment(request_key,order_id,original_id,kind,amount,method,reason,actor)
                VALUES(?,?,?,'REFUND',10,'CASH','Povraćaj','admin')
                """, UUID.randomUUID(), second, payment));
        var executor = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Boolean> refund = () -> {
                gate.await();
                try {
                    db.execute("""
                            INSERT INTO payment(request_key,order_id,original_id,kind,amount,method,reason,actor)
                            VALUES(?,?,?,'REFUND',70,'CASH','Povraćaj','admin')
                            """, UUID.randomUUID(), first, payment);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            };
            var one = executor.submit(refund);
            var two = executor.submit(refund);
            gate.countDown();
            assertNotEquals(one.get(), two.get());
            assertEquals(1, db.number("SELECT count(*) FROM payment WHERE original_id=?", payment));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test @WithMockUser(username="admin", roles="OWNER")
    void storageGuardRejectsPartialPlacementAndExcessCapacity() {
        long customer = db.insert("INSERT INTO customer(name,phone) VALUES('Provera skladišta','060123')");
        long first = tyreSet(customer);
        long second = tyreSet(customer);
        long shelf = location(4);
        assertThrows(Exception.class, () -> db.execute(
                "INSERT INTO set_location(set_id,location_id,quantity) VALUES(?,?,1)", first, shelf));
        long order = newOrder(customer);
        storage.receive(first, order, shelf, LocalDate.now().plusMonths(6),
                BigDecimal.TEN, "Prijem", UUID.randomUUID());
        assertThrows(Exception.class, () -> storage.receive(second, order, shelf, LocalDate.now().plusMonths(6),
                BigDecimal.TEN, "Prijem", UUID.randomUUID()));
        assertEquals(4, db.number("SELECT sum(quantity) FROM set_location WHERE location_id=?", shelf));
    }


}
