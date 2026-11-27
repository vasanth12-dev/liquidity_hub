package com.liquidityhub.security;

import com.liquidityhub.entity.enums.UserRole;
import com.liquidityhub.exception.UnauthorizedOperationException;
import com.liquidityhub.util.SecurityUtil;

import java.util.EnumSet;
import java.util.Set;

/**
 * Enforces entity-scoped access control on top of role-based security.
 *
 * <p>Group-level roles (treasury admin, treasury manager, finance controller)
 * have visibility across all corporate entities. The remaining operational
 * roles are restricted to data belonging to their own entity.
 */
public final class EntityAccessGuard {

    private static final Set<UserRole> GROUP_LEVEL_ROLES = EnumSet.of(
            UserRole.TREASURY_ADMIN,
            UserRole.TREASURY_MANAGER,
            UserRole.FINANCE_CONTROLLER);

    private EntityAccessGuard() {
        // Utility class - prevent instantiation.
    }

    /**
     * @return true when the current user may see data across all entities.
     */
    public static boolean isGroupLevel() {
        CustomUserDetails current = SecurityUtil.getCurrentUser();
        return current == null || GROUP_LEVEL_ROLES.contains(current.getRole());
    }

    /**
     * @return null for group-level users (no restriction), otherwise the entity
     *         id the current user is scoped to.
     */
    public static Long scopedEntityId() {
        return isGroupLevel() ? null : SecurityUtil.getCurrentUserEntityId();
    }

    /**
     * Throws if the current (entity-scoped) user attempts to access data that
     * belongs to a different corporate entity. Group-level users always pass.
     */
    public static void assertCanAccessEntity(Long entityId) {
        if (isGroupLevel()) {
            return;
        }
        Long ownEntityId = SecurityUtil.getCurrentUserEntityId();
        if (ownEntityId == null || !ownEntityId.equals(entityId)) {
            throw new UnauthorizedOperationException(
                    "You are not permitted to access data for entity " + entityId);
        }
    }
}
