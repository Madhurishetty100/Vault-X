package com.vaultx.config;

import com.vaultx.entity.User;
import com.vaultx.enums.Role;
import com.vaultx.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@RequiredArgsConstructor
public class AppStartupConfig {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Bean
    CommandLineRunner seedAdminUser() {
        return args -> {
            if (userRepository.existsByEmail("admin@vaultx.com")) {
                return;
            }
            User admin = new User();
            admin.setFullName("VaultX Administrator");
            admin.setEmail("admin@vaultx.com");
            admin.setPassword(passwordEncoder.encode("Admin@123"));
            admin.setRole(Role.ROLE_ADMIN);
            admin.setEmailVerified(true);
            admin.setTwoFactorEnabled(true);
            userRepository.save(admin);
        };
    }
}
