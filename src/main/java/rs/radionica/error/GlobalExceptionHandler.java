package rs.radionica.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

@ControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    String business(BusinessException e, HttpServletRequest req, HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.CONFLICT.value());
        return render(e.getMessage(), req, model);
    }

    @ExceptionHandler(RecordNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound(RecordNotFoundException e, HttpServletRequest req, Model model) {
        return render(e.getMessage(), req, model);
    }

    @ExceptionHandler({IllegalArgumentException.class, java.time.DateTimeException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String input(Exception e, HttpServletRequest req, Model model) {
        return render("Proverite datume, brojeve i obavezna polja.", req, model);
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    String forbidden(Exception e, HttpServletRequest req, Model model) {
        return render("Nemate ovlašćenje za ovu radnju.", req, model);
    }

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    String invalidForm(org.springframework.web.bind.MethodArgumentNotValidException e,
            HttpServletRequest req, HttpServletResponse response, Model model) {
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        String message = e.getBindingResult().getAllErrors().stream()
                .map(error -> error.getDefaultMessage())
                .filter(java.util.Objects::nonNull)
                .distinct().collect(java.util.stream.Collectors.joining(" "));
        return render(message.isBlank() ? "Proverite unete podatke." : message, req, model);
    }

    @ExceptionHandler(org.springframework.web.ErrorResponseException.class)
    String webError(org.springframework.web.ErrorResponseException e, HttpServletRequest req,
            HttpServletResponse response, Model model) {
        response.setStatus(e.getStatusCode().value());
        e.getHeaders().forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
        return render("Proverite zahtev.", req, model);
    }

    @ExceptionHandler({org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.HttpRequestMethodNotSupportedException.class})
    String mvcError(Exception e, HttpServletRequest req, HttpServletResponse response, Model model) {
        if (e instanceof org.springframework.web.ErrorResponse error) {
            response.setStatus(error.getStatusCode().value());
            error.getHeaders().forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
        } else {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
        }
        return render("Proverite zahtev.", req, model);
    }

    @ExceptionHandler(org.jdbi.v3.core.statement.UnableToExecuteStatementException.class)
    String database(Exception e, HttpServletRequest req, HttpServletResponse response, Model model) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getSQLState() != null
                    && sql.getSQLState().startsWith("23")) {
                response.setStatus(HttpStatus.CONFLICT.value());
                return render("Promena nije sačuvana. Proverite da li su termin, oznaka ili lokacija već zauzeti i "
                        + "da li su svi podaci ispravni.", req, model);
            }
        }
        response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
        return unknown(e, req, model);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    String unknown(Exception e, HttpServletRequest req, Model model) {
        String trace = UUID.randomUUID().toString();
        log.error("Request failed {}", trace, e);
        return render("Neočekivana greška. Referenca: " + trace, req, model);
    }

    private String render(String message, HttpServletRequest req, Model model) {
        model.addAttribute("message", message);
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_CUSTOMER")))
            return "portal-problem";
        var orderPath = java.util.regex.Pattern.compile("/orders/(\\d+)/.*")
                .matcher(req.getRequestURI().substring(req.getContextPath().length()));
        if (orderPath.matches()) model.addAttribute("orderId", orderPath.group(1));
        model.addAttribute("submitted",
                req.getParameterMap()
                        .entrySet()
                        .stream()
                        .filter(e -> !Set.of("_csrf", "password").contains(e.getKey()))
                        .collect(java.util.stream.Collectors.toMap(
                                Map.Entry::getKey, e -> String.join(", ", e.getValue()))));
        return "problem";
    }
}
