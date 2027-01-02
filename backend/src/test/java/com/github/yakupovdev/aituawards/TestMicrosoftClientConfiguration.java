package com.github.yakupovdev.aituawards;

import com.github.yakupovdev.aituawards.security.oidc.MicrosoftOAuth2Configuration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.util.UUID;

@TestConfiguration(proxyBeanMethods = false)
public class TestMicrosoftClientConfiguration {

    public static final UUID TENANT = UUID.fromString("4c90cda8-7109-4065-9437-19e4cd80785c");

    @Bean
    ClientRegistrationRepository clientRegistrationRepository() {
        var microsoft = ClientRegistration.withRegistrationId("microsoft")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientId("test").clientSecret("test")
                .issuerUri(MicrosoftOAuth2Configuration.issuer(TENANT))
                .authorizationUri("https://example.invalid/authorize")
                .tokenUri("https://example.invalid/token")
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid").build();
        return new InMemoryClientRegistrationRepository(microsoft);
    }
}
