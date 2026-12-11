package rs.radionica.billing.web;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import rs.radionica.billing.ExportService;

@Controller
public class ExportController {
    private final ExportService exports;

    public ExportController(ExportService exports) {
        this.exports = exports;
    }

    public static String cell(Object value) {
        String s = Objects.toString(value, "");
        if (!s.isEmpty() && "=+-@\t\r\n".indexOf(s.charAt(0)) >= 0)
            s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    @GetMapping("/exports/orders.csv")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    ResponseEntity<StreamingResponseBody> orders(
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "false") boolean open) {
        return csv("nalozi.csv", "id,subject,contact,status,arrived_at,handed_at",
                consumer -> exports.orders(q, open, consumer));
    }

    @GetMapping("/exports/payments.csv")
    @PreAuthorize("hasRole('OWNER')")
    ResponseEntity<StreamingResponseBody> payments(
            @RequestParam java.time.LocalDate from, @RequestParam java.time.LocalDate to) {
        return csv("uplate.csv", "id,order_id,kind,amount,method,created_at,actor",
                consumer -> exports.payments(from, to, consumer));
    }

    private ResponseEntity<StreamingResponseBody> csv(String name, String header,
            Consumer<Consumer<Object[]>> fetch) {
        StreamingResponseBody body = stream -> {
            var writer = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8));
            writer.write("\uFEFF" + header + "\r\n");
            try {
                fetch.accept(row -> {
                    try {
                        writer.write(Arrays.stream(row).map(ExportController::cell).collect(Collectors.joining(",")));
                        writer.write("\r\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                writer.flush();
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + name)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }
}
