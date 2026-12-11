package rs.radionica.error;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import rs.radionica.portal.web.PortalController;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MvcErrorsTest {
    @Test
    void invalidRequestsKeepTheirHttpStatus() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new PortalController(null, null, null))
                .setCustomArgumentResolvers(new org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/portal/orders/4/decision")).andExpect(status().isBadRequest());
        mvc.perform(get("/portal/orders/abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/portal/requests")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"));
    }
}
