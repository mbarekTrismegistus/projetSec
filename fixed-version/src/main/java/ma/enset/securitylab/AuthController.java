package ma.enset.securitylab;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginAttemptLimiter attempts;
    private final String dummyPasswordHash;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                          LoginAttemptLimiter attempts) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.attempts = attempts;
        this.dummyPasswordHash = encoder.encode("unused-dummy-password");
    }

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "[a-zA-Z0-9_]{3,40}") String username,
            @NotBlank @Size(min = 8, max = 100) String password) {}

    public record LoginRequest(@NotBlank @Size(max = 40) String username,
                               @NotBlank @Size(max = 100) String password) {}
    public record TokenResponse(String token, String role) {}

    @PostMapping("/register")
    public ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest request) {
        if (users.existsByUsername(request.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
        AppUser user = users.save(new AppUser(request.username(), encoder.encode(request.password()), Role.USER));
        return ResponseEntity.status(HttpStatus.CREATED).body(new TokenResponse(jwt.createToken(user), user.getRole().name()));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        if (attempts.isBlocked(request.username())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts");
        }
        AppUser user = users.findByUsername(request.username()).orElse(null);
        String hash = user == null ? dummyPasswordHash : user.getPasswordHash();
        if (!encoder.matches(request.password(), hash) || user == null) {
            if (attempts.recordFailure(request.username())) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts");
            }
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        attempts.reset(request.username());
        return new TokenResponse(jwt.createToken(user), user.getRole().name());
    }
}
