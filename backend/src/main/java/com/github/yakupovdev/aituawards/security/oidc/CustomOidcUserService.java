package com.github.yakupovdev.aituawards.security.oidc;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;

public interface CustomOidcUserService extends Converter<OAuth2LoginAuthenticationToken, OAuth2AuthenticationToken> {

    String ACCOUNT_ERROR = "microsoft_account_denied";
}
