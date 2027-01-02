package com.github.yakupovdev.aituawards.security.principal;

import java.util.UUID;

public interface AppPrincipal {

    UUID getUserId();

    default boolean isPasswordChangeRequired() {
        return false;
    }
}
