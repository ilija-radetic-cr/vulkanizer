package rs.radionica.customers.web;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import rs.radionica.customers.CustomerQueryService;
import rs.radionica.customers.CustomerService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustomerFormTest {
    private final CustomerService customers = mock(CustomerService.class);
    private final CustomerQueryService queries = mock(CustomerQueryService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new CustomerActionController(customers, queries))
                .setValidator(validator).build();
    }

    @Test
    void invalidNewCustomerKeepsOtherFieldsAndShowsFieldErrors() throws Exception {
        when(queries.customers("", 0)).thenReturn(Map.of("customers", java.util.List.of(), "q", "", "page", 0));
        mvc.perform(post("/customers/save").param("name", "  ").param("phone", "061234")
                        .param("email", "kupac@example.com"))
                .andExpect(status().isOk()).andExpect(view().name("customers"))
                .andExpect(model().attributeHasFieldErrors("customerForm", "name"))
                .andExpect(result -> assertEquals("061234", ((CustomerForm) result.getModelAndView()
                        .getModel().get("customerForm")).phone()));
        verifyNoInteractions(customers);
    }

    @Test
    void invalidEditKeepsSubmittedFieldsAndReloadsCustomer() throws Exception {
        when(queries.customer(7)).thenReturn(Map.of("c", Map.of("id", 7L)));
        mvc.perform(post("/customers/save").param("id", "7").param("name", "A".repeat(151))
                        .param("phone", "061234"))
                .andExpect(status().isOk()).andExpect(view().name("customer"))
                .andExpect(model().attributeHasFieldErrors("customerForm", "name"))
                .andExpect(result -> assertEquals("061234", ((CustomerForm) result.getModelAndView()
                        .getModel().get("customerForm")).phone()));
        verifyNoInteractions(customers);
        verify(queries).customer(7);
    }

    @Test
    void validFormPreservesTrimmingAndRedirect() throws Exception {
        when(customers.save(null, "Ana", "061", "", "")).thenReturn(8L);
        mvc.perform(post("/customers/save").param("name", " Ana ").param("phone", " 061 "))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/customers/8"));
        verify(customers).save(null, "Ana", "061", "", "");
    }
}
