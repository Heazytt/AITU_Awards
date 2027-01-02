package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.model.value.UserEmail;
import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import com.github.yakupovdev.aituawards.service.UserRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserCredentialsService credentials;
    private final UserRoleService roles;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        var login = credentials.findForLogin(UserEmail.normalize(username))
                .orElseThrow(() -> new UsernameNotFoundException("Password login unavailable"));
        var assignments = roles.getRoles(login.userId());
        if (assignments.isEmpty()) {
            throw new UsernameNotFoundException("Password login unavailable");
        }
        var authorities = assignments.stream().filter(role -> role.competitionId() == null)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.role().name())).toList();
        return new PasswordUserPrincipal(login.userId(), login.email(), login.passwordHash(),
                login.credentialVersion(), login.passwordChangeRequired(), login.credentialsNonExpired(), authorities);
    }
}
