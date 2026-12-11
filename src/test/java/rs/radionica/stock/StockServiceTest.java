package rs.radionica.stock;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import rs.radionica.error.BusinessException;
import rs.radionica.orders.OrderService;
import rs.radionica.orders.repository.OrderRepository;
import rs.radionica.shared.Audit;

class StockServiceTest {
    private final StockRepository stock = mock(StockRepository.class);
    private final OrderService orders = mock(OrderService.class);
    private final OrderRepository items = mock(OrderRepository.class);
    private final StockService service = new StockService(stock, orders, items, mock(Audit.class));

    @BeforeEach void owner() {
        when(stock.recorded(any())).thenReturn(java.util.Optional.empty());
        when(stock.lock(anyLong())).thenReturn(java.util.Optional.of(7L));
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("Ana","","ROLE_OWNER"));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void reservationUsesAvailableQuantityAndDisplayedPriceRevision() {
        when(orders.edit(8,3)).thenReturn(Map.of("id",8L,"storage_only",false));
        when(stock.balance(7)).thenReturn(java.util.Optional.of(Map.of("version",1,"available",2L,"on_hand",6L,"incoming",4L,
                "sku","V1","name","Ventil","price",BigDecimal.TEN)));
        assertThrows(BusinessException.class, () -> service.reserve(8,3,7,1,3));
        assertThrows(BusinessException.class, () -> service.reserve(8,3,7,0,2));
        verify(stock,never()).reserve(anyLong(),anyLong(),anyString(),anyInt(),any());
        service.reserve(8,3,7,1,2);
        verify(stock).reserve(8,7,"V1 · Ventil",2,BigDecimal.TEN);
        verify(orders).touch(8);
    }

    @Test void partialReceiptCannotExceedRemainingAndReplaySurvivesClosingPurchase() {
        UUID key=UUID.randomUUID();
        when(stock.outstanding(7,9)).thenReturn(java.util.Optional.of(Map.of("remaining",2L)));
        when(stock.balance(7)).thenReturn(java.util.Optional.of(Map.of("available",1L)));
        assertThrows(BusinessException.class, () -> service.record(7,9L,key,"RECEIPT",3,"D-2"));
        service.record(7,9L,key,"RECEIPT",2,"D-2");
        when(stock.recorded(key)).thenReturn(java.util.Optional.of(Map.of("purchase_id",9L,"product_id",7L,"quantity",2,"kind","RECEIPT","reason","D-2")));
        service.record(7,9L,key,"RECEIPT",2,"D-2");
        assertThrows(BusinessException.class, () -> service.record(7,null,key,"RECEIPT",2,"D-2"));
        verify(stock,times(1)).movement(7,null,9L,key,"RECEIPT",2,"D-2","Ana");
    }

    @Test void stockCorrectionMustLeaveReservedGoodsAvailable() {
        when(stock.balance(7)).thenReturn(java.util.Optional.of(Map.of("available",1L)));
        assertThrows(BusinessException.class, () -> service.record(7,null,UUID.randomUUID(),"ADJUST",-2,"Popis"));
        verify(stock,never()).movement(anyLong(),any(),any(),any(),anyString(),anyInt(),anyString(),anyString());
    }

    @Test void returningAnIssuedItemRestoresAllUnitsAndRemovesItFromBilling() {
        when(orders.edit(8,4)).thenReturn(Map.of("id",8L));
        when(items.orderItem(11,8)).thenReturn(java.util.Optional.of(Map.of("product_id",7L,"quantity",new BigDecimal("4.00"),
                "description","V1 · Ventil","approval","APPROVED","done",true)));
        service.issueOrReturn(8,4,11,true,"Vraćeno");
        verify(stock).returnItem(11);
        verify(stock).movement(7,11L,null,null,"RETURN",4,"Vraćeno","Ana");
        verify(orders).touch(8);
    }
}
