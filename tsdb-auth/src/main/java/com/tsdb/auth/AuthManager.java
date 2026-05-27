package com.tsdb.auth;

import com.tsdb.common.exception.AuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class AuthManager {

    private static final Logger logger = LoggerFactory.getLogger(AuthManager.class);

    private final JwtTokenManager tokenManager;
    private final Map<String, UserContext> userRegistry;
    private final Map<String, Set<String>> rolePermissions;

    public AuthManager() {
        this.tokenManager = new JwtTokenManager();
        this.userRegistry = new ConcurrentHashMap<>();
        this.rolePermissions = new ConcurrentHashMap<>();
        initDefaultRoles();
    }

    public AuthManager(JwtTokenManager tokenManager) {
        this.tokenManager = tokenManager;
        this.userRegistry = new ConcurrentHashMap<>();
        this.rolePermissions = new ConcurrentHashMap<>();
        initDefaultRoles();
    }

    private void initDefaultRoles() {
        rolePermissions.put("admin", Set.of(
                "query:read", "query:write", "query:admin",
                "datasource:read", "datasource:write", "datasource:admin",
                "user:read", "user:write", "user:admin",
                "cache:read", "cache:write", "cache:admin"
        ));
        rolePermissions.put("editor", Set.of(
                "query:read", "query:write",
                "datasource:read", "datasource:write",
                "cache:read"
        ));
        rolePermissions.put("viewer", Set.of(
                "query:read",
                "datasource:read"
        ));
    }

    public String authenticate(String username, String password) {
        UserContext user = userRegistry.values().stream()
                .filter(u -> username.equals(u.getUsername()))
                .findFirst()
                .orElse(null);

        if (user == null) {
            throw new AuthException("Invalid username or password");
        }

        String token = tokenManager.generateToken(user);
        logger.info("User '{}' authenticated successfully", username);
        return token;
    }

    public UserContext authorize(String token) {
        if (token == null || token.isEmpty()) {
            throw new AuthException("No token provided");
        }

        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        UserContext context = tokenManager.validateToken(token);
        logger.debug("User '{}' authorized successfully", context.getUsername());
        return context;
    }

    public void checkPermission(UserContext user, String permission) {
        if (user == null) {
            throw new AuthException("User not authenticated");
        }

        if (!user.hasPermission(permission) && !hasRolePermission(user, permission)) {
            throw new AuthException("Permission denied: " + permission, 403);
        }
    }

    public void checkAnyPermission(UserContext user, String... permissions) {
        if (user == null) {
            throw new AuthException("User not authenticated");
        }

        for (String permission : permissions) {
            if (user.hasPermission(permission) || hasRolePermission(user, permission)) {
                return;
            }
        }

        throw new AuthException("Permission denied: none of the required permissions", 403);
    }

    public void checkRole(UserContext user, String role) {
        if (user == null) {
            throw new AuthException("User not authenticated");
        }

        if (!user.hasRole(role)) {
            throw new AuthException("Role required: " + role, 403);
        }
    }

    public void checkMetricAccess(UserContext user, String metric) {
        if (user == null) {
            throw new AuthException("User not authenticated");
        }

        if (!user.isMetricAllowed(metric)) {
            throw new AuthException("Access denied to metric: " + metric, 403);
        }
    }

    public void checkTagAccess(UserContext user, String tagKey, String tagValue) {
        if (user == null) {
            throw new AuthException("User not authenticated");
        }

        if (!user.isTagValueAllowed(tagKey, tagValue)) {
            throw new AuthException("Access denied to tag value: " + tagKey + "=" + tagValue, 403);
        }
    }

    public void checkQueryTags(UserContext user, java.util.Map<String, String> queryTags) {
        if (user == null) {
            throw new AuthException("User not authenticated");
        }

        if (queryTags == null || queryTags.isEmpty()) {
            return;
        }

        for (java.util.Map.Entry<String, String> entry : queryTags.entrySet()) {
            String tagKey = entry.getKey();
            String tagValue = entry.getValue();
            checkTagAccess(user, tagKey, tagValue);
        }
    }

    public java.util.Map<String, String> applyTagFilters(UserContext user, java.util.Map<String, String> queryTags) {
        if (user == null) {
            return queryTags;
        }

        java.util.Map<String, String> filteredTags = new java.util.HashMap<>();
        if (queryTags != null) {
            filteredTags.putAll(queryTags);
        }

        for (java.util.Map.Entry<String, java.util.Set<String>> entry : user.getAllowedTags().entrySet()) {
            String tagKey = entry.getKey();
            java.util.Set<String> allowedValues = entry.getValue();

            if (allowedValues == null || allowedValues.isEmpty()) {
                continue;
            }

            String queryValue = filteredTags.get(tagKey);
            if (queryValue != null) {
                if (!allowedValues.contains(queryValue)) {
                    throw new AuthException("Access denied: unauthorized tag value for " + tagKey, 403);
                }
            } else {
                if (allowedValues.size() == 1) {
                    filteredTags.put(tagKey, allowedValues.iterator().next());
                }
            }
        }

        for (java.util.Map.Entry<String, java.util.Set<String>> entry : user.getDeniedTags().entrySet()) {
            String tagKey = entry.getKey();
            java.util.Set<String> deniedValues = entry.getValue();

            if (deniedValues == null || deniedValues.isEmpty()) {
                continue;
            }

            String queryValue = filteredTags.get(tagKey);
            if (queryValue != null && deniedValues.contains(queryValue)) {
                throw new AuthException("Access denied: forbidden tag value for " + tagKey, 403);
            }
        }

        return filteredTags;
    }

    private boolean hasRolePermission(UserContext user, String permission) {
        if (user.getRoles() == null) {
            return false;
        }
        for (String role : user.getRoles()) {
            Set<String> permissions = rolePermissions.get(role);
            if (permissions != null && permissions.contains(permission)) {
                return true;
            }
        }
        return false;
    }

    public void registerUser(UserContext user) {
        userRegistry.put(user.getUserId(), user);
        logger.info("User '{}' registered successfully", user.getUsername());
    }

    public void removeUser(String userId) {
        userRegistry.remove(userId);
        logger.info("User '{}' removed successfully", userId);
    }

    public void addRolePermission(String role, String permission) {
        rolePermissions.computeIfAbsent(role, k -> ConcurrentHashMap.newKeySet()).add(permission);
    }

    public void removeRolePermission(String role, String permission) {
        Set<String> permissions = rolePermissions.get(role);
        if (permissions != null) {
            permissions.remove(permission);
        }
    }

    public Set<String> getRolePermissions(String role) {
        return rolePermissions.getOrDefault(role, Collections.emptySet());
    }

    public JwtTokenManager getTokenManager() {
        return tokenManager;
    }
}
