package com.github.yakupovdev.aituawards.security.oidc;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.stream.Stream;

@Configuration(proxyBeanMethods = false)
public class MicrosoftOAuth2Configuration {

    private static final String TENANT_ID = "MICROSOFT_TENANT_ID";
    private static final String CLIENT_ID = "MICROSOFT_CLIENT_ID";
    private static final String CLIENT_SECRET = "MICROSOFT_CLIENT_SECRET";

    @Bean
    @Conditional(AnyMicrosoftSetting.class)
    ClientRegistrationRepository clientRegistrationRepository(Environment environment) {
        String tenant = environment.getProperty(TENANT_ID);
        String client = environment.getProperty(CLIENT_ID);
        String secret = environment.getProperty(CLIENT_SECRET);
        if (!Stream.of(tenant, client, secret).allMatch(StringUtils::hasText)) {
            throw new IllegalStateException("Set MICROSOFT_TENANT_ID, MICROSOFT_CLIENT_ID and "
                    + "MICROSOFT_CLIENT_SECRET together, or leave all three empty");
        }
        UUID tenantId;
        try {
            tenantId = UUID.fromString(tenant.strip());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("MICROSOFT_TENANT_ID must be a tenant UUID");
        }
        var registration = ClientRegistrations.fromOidcIssuerLocation(issuer(tenantId))
                .registrationId("microsoft")
                .clientName("Microsoft")
                .clientId(client)
                .clientSecret(secret)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .build();
        return new InMemoryClientRegistrationRepository(registration);
    }

    public static String issuer(UUID tenantId) {
        return "https://login.microsoftonline.com/" + tenantId + "/v2.0";
    }

    static class AnyMicrosoftSetting implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return Stream.of(TENANT_ID, CLIENT_ID, CLIENT_SECRET)
                    .map(context.getEnvironment()::getProperty).anyMatch(StringUtils::hasText);
        }
    }
}
