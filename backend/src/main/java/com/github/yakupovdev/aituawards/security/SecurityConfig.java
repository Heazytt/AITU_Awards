package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.enums.AuthenticationMethod;
import com.github.yakupovdev.aituawards.security.oidc.CustomOidcUserService;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftAuthorizationRequests;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSessionListener;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.HttpSessionMutexListener;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@Slf4j
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, CurrentUserAuthorizationManager authorization,
                                            SecurityContextRepository contexts, HttpSessionCsrfTokenRepository csrfTokens,
                                            UrlBasedCorsConfigurationSource cors, ObjectMapper json,
                                            ObjectProvider<ClientRegistrationRepository> registrations,
                                            ObjectProvider<CustomOidcUserService> oidcUserService,
                                            AuditLogService audit, SecurityContextLogoutHandler logoutHandler)
            throws Exception {
        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
                .cors(configurer -> configurer.configurationSource(cors))
                .securityContext(context -> context.securityContextRepository(contexts))
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                writeError(json, request, response, HttpStatus.UNAUTHORIZED, "Authentication required"))
                        .accessDeniedHandler((request, response, exception) ->
                                writeError(json, request, response, HttpStatus.FORBIDDEN, "Access denied")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login", "/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/me").access(authorization.passwordChangeAllowed())
                        .requestMatchers(HttpMethod.POST, "/auth/password/change")
                        .access(authorization.passwordChangeAllowed())
                        .requestMatchers("/users", "/users/**").access(authorization.activeAdmin())
                        .requestMatchers("/audit-log").access(authorization.activeAdmin())
                        .anyRequest().access(authorization.activeUser()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED));

        ClientRegistrationRepository clients = registrations.getIfAvailable();
        if (clients != null) {
            configureMicrosoft(http, clients, oidcUserService.getObject(), json, audit, logoutHandler);
        }
        return http.build();
    }

    private void configureMicrosoft(HttpSecurity http, ClientRegistrationRepository clients,
                                    CustomOidcUserService converter, ObjectMapper json,
                                    AuditLogService audit, SecurityContextLogoutHandler logoutHandler) throws Exception {
        var requests = new MicrosoftAuthorizationRequests(clients);
        var redirect = new SimpleUrlAuthenticationSuccessHandler("/me");
        redirect.setAlwaysUseDefaultTargetUrl(true);
        http.oauth2Login(oauth2 -> oauth2
                .clientRegistrationRepository(clients)
                .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(requests)
                        .authorizationRequestRepository(requests))
                .successHandler((request, response, authentication) -> {
                    try {
                        var principal = (AppPrincipal) authentication.getPrincipal();
                        audit.recordLoginSuccess(principal.getUserId(), AuthenticationMethod.MICROSOFT);
                    } catch (RuntimeException exception) {
                        logoutHandler.logout(request, response, authentication);
                        log.error("Could not record Microsoft sign-in in the audit log ({})",
                                exception.getClass().getSimpleName());
                        writeError(json, request, response, HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
                        return;
                    }
                    redirect.onAuthenticationSuccess(request, response, authentication);
                })
                .failureHandler((request, response, exception) -> {
                    String message = "Microsoft sign-in or linking request could not be completed";
                    if (exception instanceof OAuth2AuthenticationException failure
                            && CustomOidcUserService.ACCOUNT_ERROR.equals(failure.getError().getErrorCode())) {
                        message = failure.getError().getDescription();
                    }
                    writeError(json, request, response, HttpStatus.UNAUTHORIZED, message);
                })
                .withObjectPostProcessor(new ObjectPostProcessor<OAuth2LoginAuthenticationFilter>() {
                    @Override
                    public <O extends OAuth2LoginAuthenticationFilter> O postProcess(O filter) {
                        filter.setAuthenticationResultConverter(converter);
                        return filter;
                    }
                })
                .withObjectPostProcessor(new ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter>() {
                    @Override
                    public <O extends OAuth2AuthorizationRequestRedirectFilter> O postProcess(O filter) {
                        filter.setAuthenticationFailureHandler((request, response, exception) ->
                                writeError(json, request, response, HttpStatus.UNAUTHORIZED,
                                        "Microsoft authorization request could not be started"));
                        return filter;
                    }
                }));
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        var sessions = new HttpSessionSecurityContextRepository();
        sessions.setDisableUrlRewriting(true);
        return new DelegatingSecurityContextRepository(new RequestAttributeSecurityContextRepository(), sessions);
    }

    @Bean
    SecurityContextLogoutHandler sessionLogoutHandler(SecurityContextRepository contexts) {
        var logoutHandler = new SecurityContextLogoutHandler();
        logoutHandler.setSecurityContextRepository(contexts);
        return logoutHandler;
    }

    @Bean
    HttpSessionCsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SessionAuthenticationStrategy passwordSessionAuthenticationStrategy(HttpSessionCsrfTokenRepository tokens) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(tokens)));
    }

    @Bean
    HttpSessionListener sessionMutexListener() {
        return new HttpSessionMutexListener();
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(@Value("${app.auth.allowed-origins}") List<String> origins) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowCredentials(true);
        cors.validateAllowCredentials();
        cors.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Accept", "Content-Type", "X-CSRF-TOKEN"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    private static void writeError(ObjectMapper json, HttpServletRequest request, HttpServletResponse response,
                                   HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), new ErrorResponseDto(Instant.now(), status.value(),
                status.getReasonPhrase(), message, request.getRequestURI(), Map.of()));
    }
}
