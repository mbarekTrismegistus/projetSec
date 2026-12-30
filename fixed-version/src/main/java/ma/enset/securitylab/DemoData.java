package ma.enset.securitylab;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DemoData {
    @Bean
    CommandLineRunner seedUsers(UserRepository users, ResourceRepository resources, PasswordEncoder encoder) {
        return args -> {
            seed(users, encoder, "alice", "alice123", Role.USER);
            seed(users, encoder, "bob", "bob123", Role.USER);
            seed(users, encoder, "admin", "admin123", Role.ADMIN);
            if (resources.count() == 0) {
                resources.save(new Resource("Quarterly planning brief",
                        "Goals, milestones, and open questions for the upcoming quarter.",
                        users.findByUsername("alice").orElseThrow()));
                resources.save(new Resource("Operations handover",
                        "A working guide to the team's current processes and responsibilities.",
                        users.findByUsername("bob").orElseThrow()));
            }
        };
    }

    private void seed(UserRepository users, PasswordEncoder encoder, String username, String password, Role role) {
        if (!users.existsByUsername(username)) {
            users.save(new AppUser(username, encoder.encode(password), role));
        }
    }
}
