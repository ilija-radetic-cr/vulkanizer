package rs.radionica.web;

import rs.radionica.orders.OrderStep;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrderStepTest {
    private Map<String,Object> order(String status) {
        Map<String,Object> order = new HashMap<>();
        order.put("status",status);
        order.put("storage_only",false);
        order.put("dispatched",true);
        order.put("bill_needs_revision",false);
        order.put("due",BigDecimal.ZERO);
        return order;
    }

    @Test void followsPaymentAndHandover() {
        var order=order("READY");
        assertEquals("bill",OrderStep.forOrder(order,true,true,true,0,0,true,false).target());
        order.put("bill_id",1L);
        order.put("due",new BigDecimal("1200"));
        assertEquals("payment",OrderStep.forOrder(order,true,true,true,0,0,true,false).target());
        order.put("due",BigDecimal.ZERO);
        assertEquals("handover",OrderStep.forOrder(order,true,true,true,0,0,true,false).target());
        assertEquals("movement",OrderStep.forOrder(order,true,true,true,0,0,true,true).target());
    }

    @Test void guidesMechanicAndPendingApproval() {
        var order=order("WORKING");
        assertEquals("items",OrderStep.forOrder(order,false,false,true,0,1,true,false).target());
        assertEquals("READY",OrderStep.forOrder(order,false,false,true,0,0,true,false).state());
        assertNull(OrderStep.forOrder(order,false,false,true,1,0,true,false).target());
    }
}
