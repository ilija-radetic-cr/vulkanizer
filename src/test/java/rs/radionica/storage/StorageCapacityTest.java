package rs.radionica.storage;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rs.radionica.error.BusinessException;
import static org.junit.jupiter.api.Assertions.*;

class StorageCapacityTest {
    @Test void sixTyresAreDistributedTwoAndFour() {
        assertEquals(List.of(new StorageService.Placement(1, 2), new StorageService.Placement(2, 4)),
                StorageService.placements(1, 6, Map.of(2L, 4)));
    }

    @Test void primaryMustRetainAtLeastOneTyre() {
        assertThrows(BusinessException.class, () -> StorageService.placements(1, 6, Map.of(2L, 6)));
    }
}
