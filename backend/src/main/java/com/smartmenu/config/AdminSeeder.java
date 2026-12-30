package com.smartmenu.config;

import com.smartmenu.model.User;
import com.smartmenu.model.UserRole;
import com.smartmenu.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Idempotent platform admin seeder.
 * Runs on startup when app.admin.seed.email and app.admin.seed.password are configured.
 */
@Component
@RequiredArgsConstructor
public class AdminSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.seed.email:}")
    private String seedEmail;

    @Value("${app.admin.seed.username:lwena027}")
    private String seedUsername;

    @Value("${app.admin.seed.password:}")
    private String seedPassword;

    @Override
    public void run(String... args) {
        if (!StringUtils.hasText(seedEmail)) {
            return;
        }

        User existing = userRepository.findByEmail(seedEmail.trim())
                .or(() -> userRepository.findByUsername(seedUsername.trim()))
                .orElse(null);

        if (existing != null) {
            boolean changed = false;
            if (existing.getRole() != UserRole.ADMIN) {
                existing.setRole(UserRole.ADMIN);
                changed = true;
            }
            if (!existing.isActive()) {
                existing.setActive(true);
                changed = true;
            }
            if (changed) {
                userRepository.save(existing);
                logger.info("Promoted existing user {} to ADMIN", existing.getEmail());
            }
            return;
        }

        if (!StringUtils.hasText(seedPassword)) {
            logger.warn("Admin seed email {} configured without password; skipping creation", seedEmail);
            return;
        }

        User admin = new User();
        admin.setUsername(seedUsername.trim());
        admin.setEmail(seedEmail.trim());
        admin.setPassword(passwordEncoder.encode(seedPassword));
        admin.setFirstName("Platform");
        admin.setLastName("Admin");
        admin.setRestaurantName("TechWareAfrica");
        admin.setRole(UserRole.ADMIN);
        admin.setActive(true);

        userRepository.save(admin);
        logger.info("Seeded platform ADMIN user: {}", admin.getEmail());
    }
}
