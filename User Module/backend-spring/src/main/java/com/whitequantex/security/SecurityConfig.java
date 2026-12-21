package com.whitequantex.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String[] PUBLIC_AUTH_ENDPOINTS = {
            "/api/admin/login",
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/demo-login",
            "/api/auth/forgot-password",
            "/api/auth/resend-otp",
            "/api/auth/verify-otp",
            "/api/auth/reset-password",
            "/api/auth/verify-email"
    };

    private static final String[] PUBLIC_HEALTH_ENDPOINTS = {
            "/actuator/health/liveness",
            "/actuator/health/readiness"
    };

    private static final String[] PUBLIC_READ_ENDPOINTS = {
            "/api/sections/status",
            "/api/markets/**",
            "/api/market/**",
            "/api/stocks/**",
            "/api/v1/market-data/**",
            "/api/explore/overview",
            "/api/explore/companies/**",
            "/api/companies/**"
    };

    private static final String[] OPENAPI_ENDPOINTS = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html"
    };

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.cors.allowed-origins:http://localhost:7000}")
    private String allowedOriginsConfig;

    @Value("${springdoc.api-docs.enabled:true}")
    private boolean openApiEnabled;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        RequestMatcher bearerTokenRequest = request -> {
            String auth = request.getHeader("Authorization");
            return auth != null && auth.startsWith("Bearer ");
        };

        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .ignoringRequestMatchers(PUBLIC_AUTH_ENDPOINTS)
                .ignoringRequestMatchers(bearerTokenRequest)
            )
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
            )
            .authorizeHttpRequests(auth -> {
                auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .requestMatchers(HttpMethod.GET, PUBLIC_HEALTH_ENDPOINTS).permitAll()
                    .requestMatchers(PUBLIC_AUTH_ENDPOINTS).permitAll()
                    .requestMatchers(HttpMethod.GET, PUBLIC_READ_ENDPOINTS).permitAll();
                if (openApiEnabled) {
                    auth.requestMatchers(HttpMethod.GET, OPENAPI_ENDPOINTS).permitAll();
                }
                auth.requestMatchers("/api/admin/**", "/api/kyc/admin/**", "/actuator/**").hasRole("ADMIN")
                    .anyRequest().authenticated();
            })
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        List<String> origins = new ArrayList<>();
        if (allowedOriginsConfig != null && !allowedOriginsConfig.isBlank()) {
            for (String origin : allowedOriginsConfig.split(",")) {
                String trimmed = origin.trim();
                if (!trimmed.isEmpty() && !origins.contains(trimmed)) {
                    origins.add(trimmed);
                }
            }
        }

        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "Accept", "Origin", "Cookie",
                "X-Requested-With", "X-XSRF-TOKEN",
                "X-WQ-User-Id", "X-WQ-User-Email", "X-WQ-User-Name", "X-WQ-User-Username",
                "X-WQ-User-Avatar", "X-WQ-User-Headline", "X-WQ-User-Role",
                "X-WQ-User-Account-Type", "X-WQ-User-Verification"
        ));
        config.setExposedHeaders(List.of("Set-Cookie", "Authorization"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
