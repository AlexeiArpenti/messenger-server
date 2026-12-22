
package com.messenger.server.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.messenger.server.exception.ApiError;
import com.messenger.server.service.JwtService;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtService jwtService,
            ObjectMapper objectMapper
    ) throws Exception {

        JwtAuthenticationFilter jwtFilter =
                new JwtAuthenticationFilter(jwtService);

        http
                .csrf(csrf -> csrf.disable())

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/auth/**",
                                "/api/health",
                                "/ws",
                                "/ws/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                )

                .exceptionHandling(exception -> exception

                        // Пользователь не авторизован: 401
                        .authenticationEntryPoint((request, response, authException) -> {

                            writeError(
                                    response,
                                    objectMapper,
                                    HttpStatus.UNAUTHORIZED,
                                    "Сессия завершилась или вы не авторизованы. Войдите в аккаунт снова.",
                                    request.getRequestURI()
                            );
                        })

                        // Недостаточно прав: 403
                        .accessDeniedHandler((request, response, accessDeniedException) -> {

                            writeError(
                                    response,
                                    objectMapper,
                                    HttpStatus.FORBIDDEN,
                                    "У вас недостаточно прав для выполнения этого действия.",
                                    request.getRequestURI()
                            );
                        })
                )

                .addFilterBefore(
                        jwtFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    private static void writeError(
            HttpServletResponse response,
            ObjectMapper objectMapper,
            HttpStatus status,
            String message,
            String path
    ) throws IOException {

        ApiError error = new ApiError(
                status.value(),
                status.getReasonPhrase(),
                message,
                path
        );

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        objectMapper.writeValue(response.getOutputStream(), error);
    }
}
