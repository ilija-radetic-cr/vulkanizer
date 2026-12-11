package rs.radionica.orders;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.catalog.repository.CatalogRepository;
import rs.radionica.orders.repository.OrderViewRepository;
import rs.radionica.shared.Actor;
import rs.radionica.shared.FormChoices;
import rs.radionica.shared.WorkAccess;

@Service
public class OrderQueryService {
    private final OrderViewRepository orderViewRepository;
    private final CatalogRepository catalogRepository;
    private final FormChoices formChoices;
    private final WorkAccess workAccess;

    public OrderQueryService(OrderViewRepository orderViewRepository, CatalogRepository catalogRepository,
            FormChoices formChoices, WorkAccess workAccess) {
        this.workAccess = workAccess;
        this.orderViewRepository = orderViewRepository;
        this.catalogRepository = catalogRepository;
        this.formChoices = formChoices;
    }

    public Map<String, Object> orderDetails(long id, boolean finance) {
        return orderViewRepository.orderDetails(id, finance)
                .orElseThrow(() -> new rs.radionica.error.BusinessException("Nalog nije pronađen."));
    }

    public Map<String, Object> orders(boolean open, String q, int page) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("open", open);
        model.put("q", q);
        model.put("page", Math.max(0, page));
        model.put("orders", orderViewRepository.searchOrders(open, "%" + q + "%", q, Math.max(0, page) * 30, Actor.reception() ? null : Actor.name()));
        return model;
    }

    public Map<String, Object> newOrder(long accountId) {
        Map<String, Object> model = new LinkedHashMap<>();
        formChoices.populate(model);
        model.put("drafts", orderViewRepository.employeeDrafts(accountId));
        return model;
    }

    @rs.radionica.shared.transaction.JdbiTransaction(readOnly = true, repeatableRead = true)
    public Map<String, Object> order(long id) {
        workAccess.requireOrder(id);
        Map<String, Object> model = new LinkedHashMap<>();
        formChoices.populateOrder(model);
        boolean finance = Actor.reception();

        var order = orderDetails(id, finance);
        model.put("o", order);
        model.put("sets", orderViewRepository.customerSets(id, Actor.reception() ? null : Actor.name()));
        model.put("assignment", orderViewRepository.plannedAssignment(id).stream().findFirst().orElse(null));
        model.put("assignedName",
                orderViewRepository.assignedMechanic(id)
                        .stream()
                        .findFirst()
                        .map(row -> row.get("display_name"))
                        .orElse(null));
        boolean canWork =
                Actor.reception() || orderViewRepository.countAssignedEmployee(id, Actor.name()) > 0;
        model.put("canWork", canWork);
        var planned = orderViewRepository.plannedIssue(id).stream().findFirst().orElse(null);
        model.put("plannedIssue", planned);
        var items = orderViewRepository.orderItems(id);
        model.put("items", items);
        model.put("goodsOnly", !items.isEmpty() && items.stream().allMatch(i -> i.get("product_id") != null));
        if (finance) {
            model.put("agreedTotal", rs.radionica.shared.Rules.itemTotal(items.stream()
                    .filter(i -> "APPROVED".equals(i.get("approval"))).toList()));
            model.put("proposedTotal", rs.radionica.shared.Rules.itemTotal(items.stream()
                    .filter(i -> "PENDING".equals(i.get("approval"))).toList()));
        }
        model.put("services", catalogRepository.serviceOptions());
        model.put("storagePrice",
                catalogRepository.storageTariff()
                        .stream()
                        .findFirst()
                        .map(row -> row.get("price"))
                        .orElse(null));
        long pending = items.stream().filter(i -> "PENDING".equals(i.get("approval"))).count();
        long unfinished = items.stream()
                                  .filter(i
                                          -> "APPROVED".equals(i.get("approval"))
                                                  && !Boolean.TRUE.equals(i.get("done")))
                                  .count();
        model.put("pendingCount", pending);
        model.put("unfinishedCount", unfinished);
        model.put("packages", orderViewRepository.packages());
        if (finance) {
            model.put("bills", orderViewRepository.billHistory(id));
            model.put("payments", orderViewRepository.payments(id));
        }
        var movements = orderViewRepository.movements(id);
        model.put("movements", movements);
        boolean hasCompletedWork = items.stream().anyMatch(i -> Boolean.TRUE.equals(i.get("done")))
                || !movements.isEmpty();
        model.put("hasCompletedWork", hasCompletedWork);
        boolean onlyGoodsLeft = unfinished > 0 && items.stream()
                .filter(i -> "APPROVED".equals(i.get("approval")) && !Boolean.TRUE.equals(i.get("done")))
                .allMatch(i -> i.get("product_id") != null);
        model.put("step", pending == 0 && onlyGoodsLeft && canWork
                ? new OrderStep("Evidentiraj izdavanje robe", "items", null)
                : OrderStep.forOrder(order, finance, Actor.owner(), canWork, pending, unfinished,
                        hasCompletedWork,
                        planned != null && !Boolean.TRUE.equals(planned.get("issued"))));
        model.put("history", orderViewRepository.history(finance, id));
        return model;
    }
}
