package rs.radionica.customers;

import org.springframework.stereotype.Service;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.customers.repository.CustomerRepository;
import rs.radionica.shared.Audit;
import rs.radionica.shared.Rules;

@Service
public class CustomerService {
    private final CustomerRepository customerRepository;
    private final Audit audit;
    private final rs.radionica.scheduling.ScheduleService schedule;

    public CustomerService(CustomerRepository customerRepository, Audit audit,
            rs.radionica.scheduling.ScheduleService schedule) {
        this.customerRepository = customerRepository;
        this.audit = audit;
        this.schedule = schedule;
    }

    @JdbiTransaction
    public long save(Long id, String name, String phone, String email, String note) {
        name = Rules.text(name, 150);
        Rules.require(phone.length() <= 80 && email.length() <= 150 && note.length() <= 4000,
                "Predugačak podatak.");
        if (id == null)
            id = customerRepository.insertCustomer(name, phone, email, note);
        else {
            var before = customerRepository.lockCustomer(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije pronađen."));
            customerRepository.updateCustomer(name, phone, email, note, id);
            audit.log("customer", id, "PREVIOUS", before.toString());
        }
        audit.log("customer", id, "SAVED", name + " / " + phone);
        return id;
    }

    @JdbiTransaction
    public long vehicle(Long id, long customer, String registration, String description) {
        schedule.lockSchedule();
        Rules.text(registration, 40);
        Rules.text(description, 200);
        customerRepository.requireActiveCustomer(customer).orElseThrow(() -> new rs.radionica.error.BusinessException("Kupac nije dostupan."));
        if (id == null)
            id = customerRepository.insertVehicle(customer, registration.toUpperCase(), description);
        else {
            var before = customerRepository.lockVehicle(id).orElseThrow(() -> new rs.radionica.error.BusinessException("Vozilo nije pronađeno."));
            if (!java.util.Objects.equals(before.get("customer_id"), customer))
                Rules.require(customerRepository.countActiveVehicleAppointments(id) == 0,
                        "Najpre razrešite aktivne termine za ovo vozilo.");
            if (!java.util.Objects.equals(before.get("customer_id"), customer))
                Rules.require(customerRepository.countStoredVehicleSets(id) == 0,
                        "Najpre razrešite komplete na čuvanju povezane sa vozilom.");
            customerRepository.updateVehicle(customer, registration.toUpperCase(), description, id);
            audit.log("vehicle", id, "PREVIOUS", before.toString());
        }
        audit.log("vehicle", id, "SAVED", registration + " / " + description);
        return id;
    }
}
