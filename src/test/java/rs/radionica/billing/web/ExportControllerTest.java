package rs.radionica.billing.web;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import rs.radionica.billing.ExportService;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExportControllerTest {
    @Test
    void streamIncludesHeaderAndEscapesSpreadsheetFormula() throws Exception {
        var exports = mock(ExportService.class);
        doAnswer(call -> {
            Consumer<Object[]> consumer = call.getArgument(2);
            consumer.accept(new Object[]{1, "=test", "Kupac", "WAITING", null, null});
            return null;
        }).when(exports).orders(anyString(), anyBoolean(), any());
        var response = new ExportController(exports).orders("", false);
        var output = new ByteArrayOutputStream();
        response.getBody().writeTo(output);
        String csv = output.toString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFid,subject,contact,status,arrived_at,handed_at\r\n"));
        assertTrue(csv.contains("\"'=test\""));
    }

    @Test
    void emptyExportStillHasHeader() throws Exception {
        var response = new ExportController(mock(ExportService.class)).orders("", false);
        var output = new ByteArrayOutputStream();
        response.getBody().writeTo(output);
        assertEquals("\uFEFFid,subject,contact,status,arrived_at,handed_at\r\n",
                output.toString(StandardCharsets.UTF_8));
    }
}
