package com.payments.system.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityBeans {

    /** BCrypt cost 12 by default (about 250 ms on a normal core). Tests lower it for speed. */
    @Bean
    public PasswordEncoder passwordEncoder(@Value("${app.auth.bcrypt-cost:12}") int cost) {
        return new BCryptPasswordEncoder(cost);
    }
}
