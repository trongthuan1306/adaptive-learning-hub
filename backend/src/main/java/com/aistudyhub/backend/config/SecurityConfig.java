package com.aistudyhub.backend.config;

import com.aistudyhub.backend.security.JwtAuthenticationFilter;
import com.aistudyhub.backend.security.RestAccessDeniedHandler;
import com.aistudyhub.backend.security.RestAuthenticationEntryPoint;
import com.aistudyhub.backend.security.UserActivityTrackingFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final UserActivityTrackingFilter userActivityTrackingFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/auth/register",
                                "/api/auth/login",
                                "/api/auth/google",
                                "/api/auth/refresh",
                                "/api/auth/forgot-password",
                                "/api/auth/reset-password",
                                "/api/auth/verify-email",
                                "/api/auth/resend-verification",
                                "/api/payments/vnpay-return"
                        ).permitAll()

                        // Swagger / OpenAPI documentation
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/v3/api-docs.yaml"
                        ).permitAll()

                        // Public plan listing
                        .requestMatchers(HttpMethod.GET, "/api/plans").permitAll()

                        // Public share-link information only
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/public/document-share-links/*"
                        ).permitAll()

                        // Block the old anonymous shared-upload endpoint
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/public/document-share-links/**"
                        ).denyAll()

                        // Block every other public API unless explicitly allowed above
                        .requestMatchers("/api/public/**").denyAll()

                        // Admin-only manager and plan management
                        .requestMatchers("/api/admin/managers/**").hasRole("ADMIN")
                        .requestMatchers("/api/admin/plans/**").hasRole("ADMIN")

                        // Admin-only revenue dashboard
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/admin/dashboard/revenue"
                        ).hasRole("ADMIN")

                        // Admin-only subscription modification
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/users/*/subscription"
                        ).hasRole("ADMIN")

                        // Remaining admin and user-management endpoints
                        .requestMatchers("/api/admin/**")
                        .hasAnyRole("ADMIN", "MANAGER")

                        .requestMatchers("/api/users/**")
                        .hasAnyRole("ADMIN", "MANAGER")

                        // Adaptive Learning Hub course APIs
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/courses"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/courses/*/join"
                        ).hasRole("USER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/available",
                                "/api/learning/courses/enrolled"
                        ).hasRole("USER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/teaching",
                                "/api/learning/courses/*/learners"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/learning/courses/*"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/learning/courses/*/status",
                                "/api/learning/courses/*/enrollment-password"
                        ).hasRole("TEACHER")
                        .requestMatchers(HttpMethod.GET, "/api/learning/courses/*")
                        .hasAnyRole("USER", "TEACHER", "ADMIN")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/*/content"
                        ).hasAnyRole("USER", "TEACHER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/*/progress"
                        ).hasRole("USER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/courses/*/modules",
                                "/api/learning/courses/*/modules/*/lessons"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/learning/courses/*/modules/*",
                                "/api/learning/courses/*/modules/*/lessons/*"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/learning/courses/*/modules/*/position",
                                "/api/learning/courses/*/modules/*/lessons/*/position",
                                "/api/learning/courses/*/modules/*/lessons/*/status"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/learning/courses/*/modules/*",
                                "/api/learning/courses/*/modules/*/lessons/*"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/lessons/*/completion"
                        ).hasRole("USER")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/learning/lessons/*/completion"
                        ).hasRole("USER")
                        .requestMatchers(
                                "/api/learning/courses/*/skills/**",
                                "/api/learning/courses/*/skill-suggestions/**",
                                "/api/learning/courses/*/learning-strategies/**",
                                "/api/learning/courses/*/classification-groups"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/*/essays"
                        ).hasAnyRole("USER", "TEACHER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/*/essays/my-submissions"
                        ).hasRole("USER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/learning/courses/*/essays/*/submissions",
                                "/api/learning/courses/*/essays/*/roster",
                                "/api/learning/courses/*/quizzes/*/results",
                                "/api/learning/courses/*/quizzes/*/attempt-statuses"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/courses/*/essays"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/courses/*/essays/*/publish",
                                "/api/learning/courses/*/essays/generate-draft",
                                "/api/learning/courses/*/essays/*/ai-grading/queue",
                                "/api/learning/courses/*/essays/*/submissions/*/manual-grading",
                                "/api/learning/courses/*/essays/*/submissions/*/reopen",
                                "/api/learning/courses/*/essays/*/submissions/*/approve",
                                "/api/learning/courses/*/essays/*/submissions/*/release",
                                "/api/learning/courses/*/essays/*/attempts/*/reset",
                                "/api/learning/courses/*/quizzes/*/attempts/*/reset"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/learning/courses/*/essays/*/submissions/*/grading"
                        ).hasRole("TEACHER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/learning/courses/*/essays/*/attempts",
                                "/api/learning/courses/*/essays/*/attempts/*/submit",
                                "/api/learning/courses/*/essays/*/attempts/*/cancel",
                                "/api/learning/courses/*/quizzes/*/attempts",
                                "/api/learning/courses/*/quizzes/*/attempts/*/submit",
                                "/api/learning/courses/*/quizzes/*/attempts/*/cancel"
                        ).hasRole("USER")

                        // Internal APIs must never be exposed
                        .requestMatchers("/api/internal/**").denyAll()

                        // All remaining endpoints require JWT authentication
                        .anyRequest().authenticated()
                )
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                )
                .addFilterAfter(
                        userActivityTrackingFilter,
                        JwtAuthenticationFilter.class
                );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(List.of("http://localhost:5173"));
        configuration.setAllowedMethods(List.of(
                "GET",
                "POST",
                "PUT",
                "PATCH",
                "DELETE",
                "OPTIONS"
        ));
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type"
        ));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }
}
