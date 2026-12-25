package za.co.titandynamix.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import za.co.titandynamix.backend.repository.UserRepository;

@Configuration
public class SuperUserInitializer {

    @Bean
    CommandLineRunner provisionSuperUser(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JdbcTemplate jdbcTemplate,
            @Value("${app.super-user.full-name:TitanDynamix}") String fullName,
            @Value("${app.super-user.email:titandynamix@titandynamix.co.za}") String email,
            @Value("${app.super-user.password:}") String password) {
        return args -> {
            jdbcTemplate.execute("ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check");
            jdbcTemplate.execute("ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('CUSTOMER', 'BANKER', 'SUPER_USER'))");
            if (password == null || password.isBlank()) {
                return;
            }
            userRepository.findByEmail(email).ifPresentOrElse(existing -> {
                if (existing.getRole() == Role.SUPER_USER) {
                    return;
                }
                existing.setFullName(fullName);
                existing.setRole(Role.SUPER_USER);
                existing.setPassword(passwordEncoder.encode(password));
                userRepository.save(existing);
            }, () -> userRepository.save(User.builder()
                    .fullName(fullName)
                    .email(email.trim().toLowerCase())
                    .password(passwordEncoder.encode(password))
                    .role(Role.SUPER_USER)
                    .build()));
        };
    }
}
