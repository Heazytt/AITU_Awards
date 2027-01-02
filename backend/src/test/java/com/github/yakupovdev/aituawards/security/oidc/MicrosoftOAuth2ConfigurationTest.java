package com.github.yakupovdev.aituawards.security.oidc;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import static org.assertj.core.api.Assertions.assertThat;

class MicrosoftOAuth2ConfigurationTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(MicrosoftOAuth2Configuration.class)
            .withPropertyValues("MICROSOFT_TENANT_ID=", "MICROSOFT_CLIENT_ID=", "MICROSOFT_CLIENT_SECRET=");

    @Test
    void emptySettingsDoNotCreateAClient() {
        context.run(application -> assertThat(application).doesNotHaveBean(ClientRegistrationRepository.class));
    }

    @Test
    void partialSettingsFailWithAnActionableMessage() {
        context.withPropertyValues("MICROSOFT_CLIENT_ID=test").run(application -> {
            assertThat(application).hasFailed();
            assertThat(application.getStartupFailure()).hasRootCauseMessage(
                    "Set MICROSOFT_TENANT_ID, MICROSOFT_CLIENT_ID and MICROSOFT_CLIENT_SECRET together, or leave all three empty");
        });
    }
}
