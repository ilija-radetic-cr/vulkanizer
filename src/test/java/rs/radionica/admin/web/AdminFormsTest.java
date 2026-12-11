package rs.radionica.admin.web;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import rs.radionica.admin.AdminService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminFormsTest {
    @Test
    void uncheckedServiceOptionsRemainFalse() throws Exception {
        var admin = mock(AdminService.class);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        var mvc = MockMvcBuilders.standaloneSetup(new AdministrationActionController(admin))
                .setValidator(validator).build();
        mvc.perform(post("/catalog/save").param("name", "Usluga").param("unit", "kom")
                        .param("price", "12").param("minutes", "30"))
                .andExpect(status().is3xxRedirection());
        verify(admin).service(null, "Usluga", "kom", new BigDecimal("12.00"), 30, false, false, false);
    }
}
