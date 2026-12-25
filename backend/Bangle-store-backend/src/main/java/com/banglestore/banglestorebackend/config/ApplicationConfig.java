package com.banglestore.banglestorebackend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@EnableScheduling
public class ApplicationConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // OWASP-aligned cost factor 12 (cost 16 causes multi-second hashing latency / DoS risk).
        return new BCryptPasswordEncoder(12);
    }
}
