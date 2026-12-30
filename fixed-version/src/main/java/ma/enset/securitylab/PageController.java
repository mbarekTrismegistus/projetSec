package ma.enset.securitylab;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    @GetMapping({"/documents", "/documents/{id}", "/admin/users", "/admin/documents"})
    public String applicationPage() {
        return "forward:/index.html";
    }
}
