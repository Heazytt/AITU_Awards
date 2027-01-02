package com.github.yakupovdev.aituawards.security.principal;

import lombok.Getter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;
import java.util.UUID;

@Getter
public class PasswordUserPrincipal extends User implements AppPrincipal {

    private static final long serialVersionUID = 1L;

    private final UUID userId;
    private final long credentialVersion;
    private final boolean passwordChangeRequired;

    public PasswordUserPrincipal(UUID userId, String email, String passwordHash,
                                 long credentialVersion, boolean passwordChangeRequired,
                                 boolean credentialsNonExpired, Collection<SimpleGrantedAuthority> authorities) {
        super(email, passwordHash, true, true, credentialsNonExpired, true, authorities);
        this.userId = userId;
        this.credentialVersion = credentialVersion;
        this.passwordChangeRequired = passwordChangeRequired;
    }
}
