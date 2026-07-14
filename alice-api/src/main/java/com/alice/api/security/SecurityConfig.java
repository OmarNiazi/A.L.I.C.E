package com.alice.api.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private final BearerAuthenticationFilter bearerAuthenticationFilter;

    public SecurityConfig(BearerAuthenticationFilter bearerAuthenticationFilter) {
        this.bearerAuthenticationFilter = bearerAuthenticationFilter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, error) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setCharacterEncoding("UTF-8");
                    response.setContentType(MediaType.TEXT_PLAIN_VALUE);
                    response.getWriter().write(
                        "Authentication required: valid Bearer token missing");
                })
                .accessDeniedHandler((request, response, error) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setCharacterEncoding("UTF-8");
                    response.setContentType(MediaType.TEXT_PLAIN_VALUE);
                    response.getWriter().write("Access denied: " + error.getMessage());
                }))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers(HttpMethod.POST,
                    "/api/auth/login", "/api/auth/register").permitAll()
                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(
                bearerAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    /** The bearer filter belongs to Spring Security's chain, not the servlet chain twice. */
    @Bean
    FilterRegistrationBean<BearerAuthenticationFilter> bearerFilterRegistration() {
        FilterRegistrationBean<BearerAuthenticationFilter> registration =
            new FilterRegistrationBean<>(bearerAuthenticationFilter);
        registration.setEnabled(false);
        return registration;
    }
}
