package ma.enset.securitylab;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {
    private final ResourceRepository resources;
    private final JdbcTemplate jdbc;

    public ResourceController(ResourceRepository resources, JdbcTemplate jdbc) {
        this.resources = resources;
        this.jdbc = jdbc;
    }

    public record ResourceInput(@NotBlank @Size(max = 150) String title,
                                @NotBlank @Size(max = 4000) String content) {}
    public record ResourceOutput(Long id, String title, String content, Long ownerId, String ownerName) {
        static ResourceOutput from(Resource resource) {
            return new ResourceOutput(resource.getId(), resource.getTitle(), resource.getContent(),
                    resource.getOwner().getId(), resource.getOwner().getUsername());
        }
    }

    @GetMapping
    public List<ResourceOutput> list(@AuthenticationPrincipal AppUser user) {
        return resources.findByOwnerIdOrderById(user.getId()).stream().map(ResourceOutput::from).toList();
    }

    @GetMapping("/search")
    public List<ResourceOutput> search(@RequestParam String q, @AuthenticationPrincipal AppUser user) {
        String sql = "SELECT r.id, r.title, r.content, r.owner_id, u.username "
                + "FROM resources r JOIN app_users u ON u.id = r.owner_id "
                + "WHERE r.owner_id = ? AND r.title LIKE ? ORDER BY r.id";
        return jdbc.query(sql, (row, number) -> new ResourceOutput(
                row.getLong("id"), row.getString("title"), row.getString("content"),
                row.getLong("owner_id"), row.getString("username")), user.getId(), "%" + q + "%");
    }

    @GetMapping("/{id}")
    public ResourceOutput get(@PathVariable Long id, @AuthenticationPrincipal AppUser user) {
        return ResourceOutput.from(findAccessible(id, user));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResourceOutput create(@Valid @RequestBody ResourceInput input, @AuthenticationPrincipal AppUser user) {
        return ResourceOutput.from(resources.save(new Resource(input.title(), input.content(), user)));
    }

    @PutMapping("/{id}")
    public ResourceOutput update(@PathVariable Long id, @Valid @RequestBody ResourceInput input,
                                 @AuthenticationPrincipal AppUser user) {
        Resource resource = findAccessible(id, user);
        resource.setTitle(input.title());
        resource.setContent(input.content());
        return ResourceOutput.from(resources.save(resource));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AppUser user) {
        resources.delete(findAccessible(id, user));
    }

    @GetMapping(value = "/{id}/preview", produces = MediaType.TEXT_HTML_VALUE)
    public String preview(@PathVariable Long id, @AuthenticationPrincipal AppUser user) {
        Resource resource = findAccessible(id, user);
        return "<article><h2>" + HtmlUtils.htmlEscape(resource.getTitle()) + "</h2><p>"
                + HtmlUtils.htmlEscape(resource.getContent()) + "</p></article>";
    }

    private Resource find(Long id) {
        return resources.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource not found"));
    }

    private Resource findAccessible(Long id, AppUser user) {
        Resource resource = find(id);
        if (user.getRole() != Role.ADMIN && !resource.getOwner().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return resource;
    }
}
