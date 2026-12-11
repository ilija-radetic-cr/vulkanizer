package rs.radionica.storage.web;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

class StorageTemplateTest {
    @Test
    void receptionCanRenderStoragePage() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var servlet = new MockServletContext();
        var request = new MockHttpServletRequest(servlet);
        var exchange = JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(request, new MockHttpServletResponse());
        var context = new WebContext(exchange);
        context.setVariables(Map.of("reception", true, "owner", false, "user", "Prijem",
                "archived", false, "q", "", "page", 0, "stored", List.of(),
                "customers", List.of(), "vehicles", List.of(),
                "locations", List.of(Map.of("name", "A", "occupied", 0, "capacity", 4))));
        engine.process("storage", context);
    }
}
