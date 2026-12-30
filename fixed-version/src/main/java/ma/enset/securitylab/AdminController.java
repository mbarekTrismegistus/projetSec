package ma.enset.securitylab;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final UserRepository users;
    private final ResourceRepository resources;

    public AdminController(UserRepository users, ResourceRepository resources) {
        this.users = users;
        this.resources = resources;
    }

    public record UserOutput(Long id, String username, Role role) {}

    @GetMapping("/users")
    public List<UserOutput> users() {
        return users.findAll().stream()
                .map(user -> new UserOutput(user.getId(), user.getUsername(), user.getRole()))
                .toList();
    }

    @GetMapping("/resources")
    public List<ResourceController.ResourceOutput> resources() {
        return resources.findAll().stream().map(ResourceController.ResourceOutput::from).toList();
    }
}
