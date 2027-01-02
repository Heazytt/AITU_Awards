package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserMapperImpl;
import com.github.yakupovdev.aituawards.mapper.UserRoleMapperImpl;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.UserRoleSummaryDto;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.processor.UserCreationProcessor;
import com.github.yakupovdev.aituawards.processor.UserRoleProcessor;
import com.github.yakupovdev.aituawards.security.CurrentUserAuthorizationManager;
import com.github.yakupovdev.aituawards.security.SecurityConfig;
import com.github.yakupovdev.aituawards.security.oidc.CustomOidcUserService;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.AuthService;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import com.github.yakupovdev.aituawards.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({UserController.class, UserRoleController.class})
@Import({SecurityConfig.class, CurrentUserAuthorizationManager.class, UserRoleMapperImpl.class,
        UserMapperImpl.class, TestMicrosoftClientConfiguration.class})
class UserApiTest {

    private final UUID actor = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();
    private final UUID roleId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService users;

    @MockitoBean
    private UserRoleProcessor roles;

    @MockitoBean
    private CustomOidcUserService oidcUserService;

    @MockitoBean
    private UserCreationProcessor creation;

    @MockitoBean
    private UserCredentialsService credentials;

    @MockitoBean
    private AuthService auth;

    @MockitoBean
    private AuditLogService audit;

    @Test
    void anonymousRestRequestsReturnUnauthorizedAndMicrosoftEntryPointRedirects() throws Exception {
        mvc.perform(get("/api/me").contextPath("/api").accept(MediaType.TEXT_HTML))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/{id}/roles", target).contextPath("/api").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mvc.perform(get("/api/oauth2/authorization/microsoft").contextPath("/api"))
                .andExpect(status().isFound());

        verifyNoInteractions(users, roles);
    }

    @Test
    void meReturnsCurrentRolesArrayWithoutSingleRoleField() throws Exception {
        when(users.isActiveUserWithRoles(actor)).thenReturn(true);
        when(users.getMe(actor)).thenReturn(new GetMeResponseDto(actor, "user@aitu.kz", "User",
                List.of(new UserRoleSummaryDto(Role.PARTICIPANT, null),
                        new UserRoleSummaryDto(Role.EXPERT, UUID.randomUUID())), Instant.now()));

        mvc.perform(get("/api/me").contextPath("/api").session(session(Set.of(Role.PARTICIPANT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2))
                .andExpect(jsonPath("$.roles[0].role").value("PARTICIPANT"))
                .andExpect(jsonPath("$.roles[1].competitionId").isString())
                .andExpect(jsonPath("$.role").doesNotHaveJsonPath());
    }

    @Test
    void existingSessionUsesLivePermissionsForEveryRequest() throws Exception {
        MockHttpSession session = session(Set.of(Role.ADMIN, Role.EXPERT));
        when(users.isActiveGlobalAdmin(actor)).thenReturn(true, false, true);
        when(users.isActiveUserWithRoles(actor)).thenReturn(true, false);
        when(users.getMe(actor)).thenReturn(new GetMeResponseDto(actor, "user@aitu.kz", "User",
                List.of(new UserRoleSummaryDto(Role.EXPERT, null)), Instant.now()));

        mvc.perform(get("/api/users/{id}/roles", target).contextPath("/api").session(session))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/users/{id}/roles", target).contextPath("/api").session(session))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me").contextPath("/api").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/users/{id}/roles", target).contextPath("/api").session(session))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me").contextPath("/api").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void participantCannotManageAssignments() throws Exception {
        mvc.perform(post("/api/users/{id}/roles", target).contextPath("/api")
                        .session(session(Set.of(Role.PARTICIPANT))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"role":"EXPERT"}
                                """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(roles);
    }

    @Test
    void validatesRequiredRolesAndNestedRoleElements() throws Exception {
        when(users.isActiveGlobalAdmin(actor)).thenReturn(true);
        MockHttpSession session = session(Set.of(Role.ADMIN));
        for (String invalidRoles : List.of("null", "[]", "[null]", "[{}]")) {
            mvc.perform(post("/api/users").contextPath("/api").session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"user@aitu.kz","name":"User","roles":%s}
                                    """.formatted(invalidRoles)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.fieldErrors.*").isNotEmpty());
        }
        verifyNoInteractions(creation);
    }

    @Test
    void roleEndpointsReturnCreatedNoContentAndBusinessErrors() throws Exception {
        when(users.isActiveGlobalAdmin(actor)).thenReturn(true);
        MockHttpSession session = session(Set.of(Role.ADMIN));
        var request = new CreateUserRoleRequestDto(Role.EXPERT, null);
        when(roles.grantRole(target, request, actor))
                .thenReturn(new UserRoleDto(roleId, target, Role.EXPERT, null))
                .thenThrow(new ConflictException("Role is already assigned in this context"));
        doThrow(new NotFoundException("Role assignment not found"))
                .when(roles).revokeRole(target, roleId, actor, null);

        mvc.perform(post("/api/users/{id}/roles", target).contextPath("/api").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"role":"EXPERT","competitionId":null,"createdBy":"ignored"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(roleId.toString()))
                .andExpect(jsonPath("$.role").value("EXPERT"));
        mvc.perform(post("/api/users/{id}/roles", target).contextPath("/api").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"role":"EXPERT"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Role is already assigned in this context"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
        mvc.perform(delete("/api/users/{id}/roles/{roleId}", target, roleId).contextPath("/api").session(session).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Role assignment not found"));
        mvc.perform(delete("/api/users/{id}/roles/{roleId}", target, UUID.randomUUID())
                        .contextPath("/api").session(session).with(csrf()))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
    }

    private MockHttpSession session(Set<Role> roles) {
        var token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", "oidc-user"));
        var authorities = roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role.name())).toList();
        var principal = new UserPrincipal(actor, roles, authorities, new DefaultOidcUser(authorities, token));
        var authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
        var session = new MockHttpSession();
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(authentication));
        return session;
    }
}
