package rs.radionica.config;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.containsString;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.sql.Timestamp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rs.radionica.portal.CustomerUser;
import rs.radionica.portal.PortalService;
import rs.radionica.shared.FormChoices;
import rs.radionica.error.RecordNotFoundException;
import rs.radionica.config.repository.AccountRepository;
import rs.radionica.portal.repository.PortalRepository;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "app.admin-password=test-only-password", "app.demo=false"})
@AutoConfigureMockMvc
class PortalWebSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean Bootstrap bootstrap;
    @MockitoBean rs.radionica.stock.StockRepository stock;
    @MockitoBean rs.radionica.dashboard.DashboardService home;
    @MockitoBean rs.radionica.orders.repository.OrderViewRepository orderViews;
    @MockitoBean DataSource dataSource;
    @MockitoBean AccountRepository accounts;
    @MockitoBean PortalRepository portal;
    @MockitoBean PortalService portalService;
    @MockitoBean FormChoices choices;
    @MockitoBean rs.radionica.customers.CustomerQueryService customerQueries;
    @MockitoBean rs.radionica.customers.CustomerService customers;
    @MockitoBean rs.radionica.orders.OrderQueryService orderQueries;
    @MockitoBean rs.radionica.orders.OrderService orders;
    @MockitoBean rs.radionica.billing.BillingService billing;

    @Test
    void dashboardSeparatesOverdueArrivalFromPausedJobStillOccupyingABay() throws Exception {
        when(accounts.countCurrentSessions(anyLong(),anyLong())).thenReturn(1L);
        var late = new java.util.HashMap<String,Object>();
        late.put("starts_at", Timestamp.valueOf("2026-12-10 09:00:00"));
        late.put("customer_name","Jelena"); late.put("registration","BG-101");
        late.put("description","Sezonska zamena"); late.put("bay_name","Mesto 2");
        late.put("mechanic_name","Vlada"); late.put("set_label","Zima 17");
        late.put("location_name","B-3"); late.put("prepared",false); late.put("status","BOOKED");
        late.put("id",8L); late.put("version",2);
        var floor = Map.of("id",11L,"subject","Popravka", "display_name","Milan", "status","PAUSED",
                "pause_reason","Čeka se ventil", "occupies_bay",true,"bay_name","Dizalica 1");
        when(home.dashboard()).thenReturn(Map.of("appointments",List.of(),"lateAppointments",List.of(late),
                "shopFloor",List.of(floor),"needsApproval",List.of(),"readyOrders",List.of(),
                "unassignedOrders",List.of(),"storageVisits",List.of()));
        mvc.perform(get("/").with(user(new WorkshopUser(1,0,"radnik","unused","RECEPTION"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("BG-101")))
                .andExpect(content().string(containsString("Čeka se ventil")))
                .andExpect(content().string(containsString("Dizalica 1")));
    }

    @Test
    void stockPageShowsRealReservationAndDeliveryControlsToReception() throws Exception {
        when(accounts.countCurrentSessions(anyLong(),anyLong())).thenReturn(1L);
        var product = Map.<String,Object>of("id",3L,"sku","V-5","name","Ventil","on_hand",8L,
                "reserved",2L,"available",6L,"minimum",3,"price",250,"version",0,"incoming",4L);
        when(stock.search("",false,0)).thenReturn(List.of(product));
        when(stock.balance(3)).thenReturn(java.util.Optional.of(product));
        when(stock.purchases(3)).thenReturn(List.of(Map.of("id",9L,"supplier","Test dobavljač","reference","P-1",
                "expected","2027-01-10","quantity",4,"remaining",4)));
        when(orderQueries.orderDetails(8,true)).thenReturn(Map.of("id",8L,"subject","Prodaja","status","WAITING","version",2,"storage_only",false));
        var staff = new WorkshopUser(1,0,"radnik","unused","RECEPTION");
        mvc.perform(get("/stock").with(user(staff)).param("order","8").param("product","3"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("V-5")))
                .andExpect(content().string(containsString("Primi po porudžbini")))
                .andExpect(content().string(containsString("/orders/8/stock/reserve")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Novi artikal"))));
        var mechanic = new WorkshopUser(2,0,"majstor","unused","MECHANIC");
        mvc.perform(get("/stock").with(user(mechanic))).andExpect(status().isForbidden());
    }

    @Test
    void paymentFormRendersValidationErrorOnOrder() throws Exception {
        when(accounts.countCurrentSessions(anyLong(), anyLong())).thenReturn(1L);
        var order = new java.util.HashMap<String, Object>();
        order.put("id", 4L); order.put("status", "HANDED"); order.put("subject", "Pregled");
        order.put("contact", ""); order.put("note", ""); order.put("storage_only", true);
        order.put("bill_id", 1L); order.put("bill_needs_revision", false);
        order.put("total", new java.math.BigDecimal("100")); order.put("paid", java.math.BigDecimal.ZERO);
        order.put("due", new java.math.BigDecimal("100"));
        for (String key : List.of("customer_id", "bay_id", "mechanic_id", "version", "priority", "dispatched"))
            order.put(key, null);
        var model = new java.util.HashMap<String, Object>();
        model.put("o", order); model.put("step", new rs.radionica.orders.OrderStep("Uplata", "payment", null));
        for (String key : List.of("items", "movements", "payments", "bills", "history", "sets"))
            model.put(key, List.of());
        model.put("canWork", false); model.put("pendingCount", 0); model.put("unfinishedCount", 0);
        when(orderQueries.order(4)).thenReturn(model);
        var employee = new WorkshopUser(2, 0, "owner", "unused", "OWNER");
        mvc.perform(post("/orders/4/pay").with(user(employee)).with(csrf())
                        .param("requestKey", "b485a4e1-96b3-4f3d-a89c-d9aff478c117")
                        .param("amount", "-1").param("method", "CASH"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unesite ispravan pozitivan iznos.")));
        org.mockito.Mockito.verifyNoInteractions(billing);
    }

    @Test
    void invalidOrderReturnsFormWithSubmittedContact() throws Exception {
        when(accounts.countCurrentSessions(anyLong(), anyLong())).thenReturn(1L);
        when(orderQueries.newOrder(2)).thenReturn(Map.of("customers", List.of(), "vehicles", List.of(), "drafts", List.of()));
        var employee = new WorkshopUser(2, 0, "owner", "unused", "OWNER");
        mvc.perform(get("/orders/new").with(user(employee))).andExpect(status().isOk());
        mvc.perform(post("/orders/create").with(user(employee)).with(csrf())
                        .param("requestKey", "b485a4e1-96b3-4f3d-a89c-d9aff478c117")
                        .param("subject", " ").param("contact", "061234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unesite vozilo ili predmet rada.")))
                .andExpect(content().string(containsString("061234")));
        org.mockito.Mockito.verifyNoInteractions(orders);
    }

    @Test
    void customerFormRendersAndKeepsValuesAfterValidationError() throws Exception {
        when(accounts.countCurrentSessions(anyLong(), anyLong())).thenReturn(1L);
        when(customerQueries.customers("", 0)).thenReturn(Map.of("q", "", "page", 0, "customers", List.of()));
        var employee = new WorkshopUser(2, 0, "owner", "unused", "OWNER");
        mvc.perform(get("/customers").with(user(employee))).andExpect(status().isOk());
        mvc.perform(post("/customers/save").with(user(employee)).with(csrf())
                        .param("name", " ").param("phone", "061234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unesite ime kupca.")))
                .andExpect(content().string(containsString("061234")));
        org.mockito.Mockito.verifyNoInteractions(customers);
    }

    @Test
    void customerEditRendersSubmittedValuesAfterValidationError() throws Exception {
        when(accounts.countCurrentSessions(anyLong(), anyLong())).thenReturn(1L);
        var model = new java.util.HashMap<String, Object>();
        model.put("c", Map.of("id", 7L, "name", "Ana", "phone", "061", "email", "", "note", ""));
        model.put("vehicles", List.of());
        model.put("orders", List.of());
        model.put("sets", List.of());
        when(customerQueries.customer(7)).thenReturn(model);
        var employee = new WorkshopUser(2, 0, "owner", "unused", "OWNER");
        mvc.perform(get("/customers/7").with(user(employee))).andExpect(status().isOk());
        mvc.perform(post("/customers/save").with(user(employee)).with(csrf())
                        .param("id", "7").param("name", " ").param("phone", "065555"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unesite ime kupca.")))
                .andExpect(content().string(containsString("065555")));
        org.mockito.Mockito.verifyNoInteractions(customers);
    }

    @Test
    void invalidVehicleKeepsValuesOnCustomerPage() throws Exception {
        when(accounts.countCurrentSessions(anyLong(), anyLong())).thenReturn(1L);
        var model = new java.util.HashMap<String, Object>();
        model.put("c", Map.of("id", 7L, "name", "Ana", "phone", "061", "email", "", "note", ""));
        model.put("vehicles", List.of());
        model.put("orders", List.of());
        model.put("sets", List.of());
        when(customerQueries.customer(7)).thenReturn(model);
        var employee = new WorkshopUser(2, 0, "owner", "unused", "OWNER");
        mvc.perform(post("/vehicles/save").with(user(employee)).with(csrf())
                        .param("customer", "7").param("registration", " ").param("description", "Fiat"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unesite registraciju.")))
                .andExpect(content().string(containsString("Fiat")));
        org.mockito.Mockito.verifyNoInteractions(customers);
    }

    @Test
    void customerCanOpenPortalButNotStaffPages() throws Exception {
        when(portal.activeSession(anyLong(), anyLong())).thenReturn(1L);
        when(portal.requests(1)).thenReturn(List.of(Map.of("id", 7L, "description", "Zamena",
                "preferred_start", Timestamp.valueOf("2030-06-01 10:00:00"), "status", "PENDING", "note", "")));
        when(portalService.order(1, 4)).thenReturn(Map.of("id", 4L, "subject", "Servis", "status", "WORKING",
                "arrived_at", Timestamp.valueOf("2030-06-01 10:00:00"), "version", 2));
        when(portal.pendingItems(1, 4)).thenReturn(List.of(Map.of("id", 5L, "description", "Popravka",
                "quantity", 1, "unit", "kom", "price", 500)));
        when(portalService.orderBalance(1, 4)).thenReturn(Map.of("bill_id", 8L, "total", 500,
                "paid", 0, "due", 500, "bill_needs_revision", false));
        when(portalService.order(1, 99)).thenThrow(new RecordNotFoundException("Zapis nije pronađen."));
        var customer = new CustomerUser(1, 0, "kupac:test", "unused");
        mvc.perform(get("/portal").with(user(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Čeka obradu")));
        mvc.perform(get("/portal/orders/4").with(user(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Predloženi dodatni radovi")))
                .andExpect(content().string(containsString("Interni obračun")));
        mvc.perform(get("/portal/orders/99").with(user(customer))).andExpect(status().isNotFound());
        mvc.perform(get("/customers/2").with(user(customer))).andExpect(status().isForbidden());
        mvc.perform(get("/portal-requests").with(user(customer))).andExpect(status().isForbidden());
        mvc.perform(post("/portal/appointments").with(user(customer)).with(csrf())
                        .param("requestKey", "b485a4e1-96b3-4f3d-a89c-d9aff478c117")
                        .param("service","1").param("quantity","1").param("minutes","30")
                        .param("start", "2030-06-01T10:00"))
                .andExpect(redirectedUrl("/portal"));
        mvc.perform(post("/settings/resource").with(user(customer)).with(csrf())
                        .param("type", "location").param("name", "X").param("capacity", "4"))
                .andExpect(status().isForbidden());
    }

    @Test
    void portalOffersOnlySelectableTimesAndRefreshesThemOnContention() throws Exception {
        when(portal.activeSession(anyLong(), anyLong())).thenReturn(1L);
        var customer = new CustomerUser(1, 0, "kupac:test", "unused");
        var date = java.time.LocalDate.now(rs.radionica.scheduling.ScheduleService.ZONE).plusDays(2);
        var first = date.atTime(10,0);
        var next = first.plusHours(1);
        when(portalService.services()).thenReturn(List.of(Map.of("id",1L,"name","Zamena","minutes",30,"per_unit",false,"unit","komplet")));
        when(portalService.availability(1,1,1,date,null,null)).thenReturn(
                new PortalService.Availability("Zamena · 1 komplet",30,Map.of(date,List.of(first))),
                new PortalService.Availability("Zamena · 1 komplet",30,Map.of(date,List.of(next))));
        mvc.perform(get("/portal").with(user(customer)).param("service","1").param("from",date.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString(first.toString())))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("datetime-local"))));
        var key = java.util.UUID.randomUUID();
        when(portalService.book(key,1,1,1,null,null,first,30,"Dolazim kombijem"))
                .thenThrow(new rs.radionica.error.BusinessException("Taj termin više nije slobodan."));
        mvc.perform(post("/portal/appointments").with(user(customer)).with(csrf()).param("requestKey",key.toString())
                        .param("service","1").param("quantity","1").param("minutes","30").param("from",date.toString())
                        .param("start",first.toString()).param("note","Dolazim kombijem"))
                .andExpect(status().isConflict()).andExpect(content().string(containsString("više nije slobodan")))
                .andExpect(content().string(containsString(next.toString())))
                .andExpect(content().string(containsString("Dolazim kombijem")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(first.toString()))));
    }

    @Test
    void employeeCanManageRequestsButCannotEnterCustomerPortal() throws Exception {
        when(accounts.countCurrentSessions(anyLong(), anyLong())).thenReturn(1L);
        var employee = new WorkshopUser(2, 0, "owner", "unused", "OWNER");
        mvc.perform(get("/portal-requests").with(user(employee))).andExpect(status().isOk());
        mvc.perform(get("/portal").with(user(employee))).andExpect(status().isForbidden());
    }

    @Test
    void customerSessionStopsWhenAccountIsDisabled() throws Exception {
        when(portal.activeSession(anyLong(), anyLong())).thenReturn(0L);
        var customer = new CustomerUser(1, 0, "kupac:test", "unused");
        mvc.perform(get("/portal").with(user(customer)))
                .andExpect(redirectedUrl("/login?accessChanged"));
    }
}
