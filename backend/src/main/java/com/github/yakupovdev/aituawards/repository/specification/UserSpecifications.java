package com.github.yakupovdev.aituawards.repository.specification;

import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.Locale;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UserSpecifications {

    public static Specification<User> activeUsers(Role role, String search) {
        return Specification.allOf(active(), hasRole(role), containsNameOrEmail(search));
    }

    private static Specification<User> active() {
        return (root, query, builder) -> builder.and(
                builder.isFalse(root.get("deleted")),
                builder.isFalse(root.get("blocked"))
        );
    }

    private static Specification<User> hasRole(Role role) {
        return (root, query, builder) -> role == null
                ? builder.conjunction()
                : builder.equal(root.get("role"), role);
    }

    private static Specification<User> containsNameOrEmail(String search) {
        if (!StringUtils.hasText(search)) {
            return (root, query, builder) -> builder.conjunction();
        }

        String normalized = search.trim().toLowerCase(Locale.ROOT);
        String escaped = normalized.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        String pattern = "%" + escaped + "%";
        return (root, query, builder) -> builder.or(
                builder.like(builder.lower(root.get("displayName")), pattern, '\\'),
                builder.like(builder.lower(root.get("email")), pattern, '\\')
        );
    }
}
