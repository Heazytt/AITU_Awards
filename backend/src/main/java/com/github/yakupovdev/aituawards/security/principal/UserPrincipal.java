package com.github.yakupovdev.aituawards.security.principal;

import com.github.yakupovdev.aituawards.model.enums.Role;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

@Getter
public class UserPrincipal extends DefaultOidcUser implements AppPrincipal {

    private static final long serialVersionUID = 1L;

    private final UUID userId;
    private final Set<Role> roles;

    public UserPrincipal(UUID userId, Set<Role> roles,
                         Collection<? extends GrantedAuthority> authorities,
                         OidcUser oidcUser) {
        super(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo());
        this.userId = userId;
        this.roles = Set.copyOf(roles);
    }
}
