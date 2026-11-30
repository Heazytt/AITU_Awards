package com.github.yakupovdev.aituawards.repository.specification;

import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserSpecificationsTest {

    @Test
    @SuppressWarnings("unchecked")
    void filtersActiveUsersByRoleAndEscapedNameOrEmail() {
        Root<User> root = mock(Root.class);
        CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Path<Boolean> deleted = mock(Path.class);
        Path<Boolean> blocked = mock(Path.class);
        Path<Role> role = mock(Path.class);
        Path<String> name = mock(Path.class);
        Path<String> email = mock(Path.class);
        Expression<String> lowerName = mock(Expression.class);
        Expression<String> lowerEmail = mock(Expression.class);

        when(root.<Boolean>get("deleted")).thenReturn(deleted);
        when(root.<Boolean>get("blocked")).thenReturn(blocked);
        when(root.<Role>get("role")).thenReturn(role);
        when(root.<String>get("displayName")).thenReturn(name);
        when(root.<String>get("email")).thenReturn(email);
        when(builder.lower(name)).thenReturn(lowerName);
        when(builder.lower(email)).thenReturn(lowerEmail);

        UserSpecifications.activeUsers(Role.EXPERT, " AITU_% ")
                .toPredicate(root, null, builder);

        verify(builder).isFalse(deleted);
        verify(builder).isFalse(blocked);
        verify(builder).equal(role, Role.EXPERT);
        verify(builder).like(lowerName, "%aitu\\_\\%%", '\\');
        verify(builder).like(lowerEmail, "%aitu\\_\\%%", '\\');
    }
}
