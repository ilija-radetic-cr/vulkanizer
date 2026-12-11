package rs.radionica.customers;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.portal.repository.PortalRepository;

@Service
public class CustomerQueryService {
    private final CustomerRepository customerRepository;
    private final PortalRepository portalRepository;

    public CustomerQueryService(CustomerRepository customerRepository, PortalRepository portalRepository) {
        this.customerRepository = customerRepository;
        this.portalRepository = portalRepository;
    }

    public Map<String, Object> customers(String q, int page) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("q", q);
        model.put("page", Math.max(0, page));
        model.put("customers", customerRepository.searchCustomers("%" + q + "%", Math.max(0, page) * 30));
        return model;
    }

    public Map<String, Object> customer(long id) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("c", customerRepository.customer(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije pronađen.")));
        model.put("portalAccount", portalRepository.accountForCustomer(id).stream().findFirst().orElse(null));
        model.put("vehicles", customerRepository.vehicles(id));
        model.put("orders", customerRepository.orderHistory(id));
        model.put("sets", customerRepository.sets(id));
        return model;
    }
}
