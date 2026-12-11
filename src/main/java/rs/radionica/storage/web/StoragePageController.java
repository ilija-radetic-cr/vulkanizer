package rs.radionica.storage.web;

import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import rs.radionica.storage.StorageQueryService;

@Controller
public class StoragePageController {
    private final StorageQueryService storageQueryService;

    public StoragePageController(StorageQueryService storageQueryService) {
        this.storageQueryService = storageQueryService;
    }

    @GetMapping("/storage/calls")
    @PreAuthorize("hasAnyRole('OWNER','RECEPTION')")
    String calls(Model model) {
        model.addAllAttributes(storageQueryService.calls());
        return "calls";
    }

    @GetMapping("/storage/preparation")
    String preparation(@RequestParam(required = false) LocalDate date, Model model) {
        model.addAllAttributes(storageQueryService.preparation(date));
        return "preparation";
    }

    @GetMapping("/storage")
    String storage(@RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "false") boolean archived,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAllAttributes(storageQueryService.storage(q, archived, page));
        return "storage";
    }

    @GetMapping("/storage/{id}")
    String set(@PathVariable long id, Model model) {
        model.addAllAttributes(storageQueryService.set(id));
        return "set";
    }
}
