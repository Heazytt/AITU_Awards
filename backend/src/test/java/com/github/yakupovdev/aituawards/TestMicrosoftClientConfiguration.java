package com.github.yakupovdev.aituawards;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

@TestConfiguration(proxyBeanMethods = false)
public class TestMicrosoftClientConfiguration {

    @Bean
    ClientRegistrationRepository clientRegistrationRepository() {
        var microsoft = ClientRegistration.withRegistrationId("microsoft")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientId("test").clientSecret("test")
                .authorizationUri("https://example.invalid/authorize")
                .tokenUri("https://example.invalid/token")
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid").build();
        return new InMemoryClientRegistrationRepository(microsoft);
    }
}
