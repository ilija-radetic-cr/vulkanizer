package rs.radionica.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.jdbi.v3.core.statement.UnableToExecuteStatementException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void constraintViolationReturnsConflict() {
        var response = new MockHttpServletResponse();
        var error = new UnableToExecuteStatementException(
                "database error", new SQLException("constraint", "23505"), null);
        String view = handler.database(error, new MockHttpServletRequest(), response, new ConcurrentModel());
        assertEquals(HttpStatus.CONFLICT.value(), response.getStatus());
        assertEquals("problem", view);
    }

    @Test
    void databaseFailureReturnsInternalErrorAndReference() {
        var response = new MockHttpServletResponse();
        var model = new ConcurrentModel();
        var error = new UnableToExecuteStatementException(
                "database error", new SQLException("failure", "08006"), null);
        String view = handler.database(error, new MockHttpServletRequest(), response, model);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), response.getStatus());
        assertEquals("problem", view);
        assertTrue(model.getAttribute("message").toString().contains("Referenca"));
    }

    @Test
    void businessConflictRetainsItsStatus() {
        var response = new MockHttpServletResponse();
        handler.business(new BusinessException("Konflikt"), new MockHttpServletRequest(), response,
                new ConcurrentModel());
        assertEquals(HttpStatus.CONFLICT.value(), response.getStatus());
    }
}
