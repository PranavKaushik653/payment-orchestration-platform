package com.payments.system.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Enables CORS for local frontend development and hosted UI origins at highest filter precedence,
 * ensuring preflight OPTIONS and auth error responses include CORS headers.
 */
@Configuration
public class CorsConfig {

    /** Extra allowed origins for hosted UIs, comma separated, e.g. https://my-ui.pages.dev */
    @Value("${app.cors.allowed-origins:}")
    private String extraAllowedOrigins;

    /** Localhost origins are only allowed in development (the 'demo' profile); production lists real origins only. */
    @Value("${app.cors.allow-localhost:false}")
    private boolean allowLocalhost;

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilterRegistration() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = new ArrayList<>();
        if (allowLocalhost) origins.addAll(List.of("http://localhost:*", "http://127.0.0.1:*"));
        Arrays.stream(extraAllowedOrigins.split(","))
                .map(String::trim)
                .filter(o -> !o.isEmpty())
                .forEach(origins::add);
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Idempotency-Key", "X-API-Key"));
        config.setExposedHeaders(List.of("Idempotency-Key", "X-Idempotency-Key", "X-Webhook-Signature"));
        config.setAllowCredentials(false);   // auth uses an Authorization header, not cookies
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        source.registerCorsConfiguration("/actuator/**", config);

        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }
}
