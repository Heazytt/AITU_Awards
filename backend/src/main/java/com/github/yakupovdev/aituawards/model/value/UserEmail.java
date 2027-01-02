package com.github.yakupovdev.aituawards.model.value;

import org.springframework.util.StringUtils;

import java.util.Locale;

public final class UserEmail {

    private UserEmail() {
    }

    public static String normalize(String email) {
        return StringUtils.hasText(email) ? email.trim().toLowerCase(Locale.ROOT) : null;
    }
}
