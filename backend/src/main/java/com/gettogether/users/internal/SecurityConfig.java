package com.gettogether.users.internal;

import com.gettogether.shared.ErrorResponse;
import com.gettogether.users.UserTokenAuthenticator;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, UserTokenAuthenticator authenticator,
                                           UserRepository userRepository, JsonMapper jsonMapper) throws Exception {
        return http
                .cors(withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new JwtAuthenticationFilter(authenticator), AnonymousAuthenticationFilter.class)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, failure) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, jsonMapper))
                        .accessDeniedHandler((request, response, failure) ->
                                writeError(response, HttpStatus.FORBIDDEN, jsonMapper)))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/auth/**", "/ws/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/photos/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/calendar/oauth/callback").permitAll()
                        .requestMatchers("/admin/**").access(adminOnly(userRepository))
                        .anyRequest().authenticated())
                .build();
    }

    /** Reads the role from the database, so that a change applies to tokens that were already issued. */
    private static AuthorizationManager<RequestAuthorizationContext> adminOnly(UserRepository userRepository) {
        return (authentication, context) -> new AuthorizationDecision(
                authentication.get().getPrincipal() instanceof Long userId
                        && userRepository.existsByIdAndRole(userId, Role.ADMIN));
    }

    private static void writeError(HttpServletResponse response, HttpStatus status, JsonMapper jsonMapper)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(),
                new ErrorResponse(status.value(), status.getReasonPhrase()));
    }

    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
