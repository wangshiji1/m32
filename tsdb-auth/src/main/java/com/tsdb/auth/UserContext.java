package com.tsdb.auth;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class UserContext {

    private String userId;
    private String username;
    private Set<String> roles;
    private Set<String> permissions;
    private Map<String, Set<String>> allowedTags;
    private Map<String, Set<String>> deniedTags;
    private Set<String> allowedMetrics;
    private Set<String> deniedMetrics;
    private long expiresAt;

    public UserContext() {
        this.allowedTags = new HashMap<>();
        this.deniedTags = new HashMap<>();
    }

    public UserContext(String userId, String username, Set<String> roles, Set<String> permissions) {
        this.userId = userId;
        this.username = username;
        this.roles = roles;
        this.permissions = permissions;
        this.allowedTags = new HashMap<>();
        this.deniedTags = new HashMap<>();
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public void setRoles(Set<String> roles) {
        this.roles = roles;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<String> permissions) {
        this.permissions = permissions;
    }

    public Map<String, Set<String>> getAllowedTags() {
        return allowedTags;
    }

    public void setAllowedTags(Map<String, Set<String>> allowedTags) {
        this.allowedTags = allowedTags;
    }

    public void addAllowedTag(String tagKey, Set<String> allowedValues) {
        this.allowedTags.put(tagKey, allowedValues);
    }

    public Map<String, Set<String>> getDeniedTags() {
        return deniedTags;
    }

    public void setDeniedTags(Map<String, Set<String>> deniedTags) {
        this.deniedTags = deniedTags;
    }

    public void addDeniedTag(String tagKey, Set<String> deniedValues) {
        this.deniedTags.put(tagKey, deniedValues);
    }

    public Set<String> getAllowedMetrics() {
        return allowedMetrics;
    }

    public void setAllowedMetrics(Set<String> allowedMetrics) {
        this.allowedMetrics = allowedMetrics;
    }

    public Set<String> getDeniedMetrics() {
        return deniedMetrics;
    }

    public void setDeniedMetrics(Set<String> deniedMetrics) {
        this.deniedMetrics = deniedMetrics;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }

    public boolean hasRole(String role) {
        return roles != null && roles.contains(role);
    }

    public boolean hasPermission(String permission) {
        return permissions != null && permissions.contains(permission);
    }

    public boolean hasAnyRole(String... roles) {
        if (this.roles == null) {
            return false;
        }
        for (String role : roles) {
            if (this.roles.contains(role)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAnyPermission(String... permissions) {
        if (this.permissions == null) {
            return false;
        }
        for (String permission : permissions) {
            if (this.permissions.contains(permission)) {
                return true;
            }
        }
        return false;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() > expiresAt;
    }

    public boolean isMetricAllowed(String metric) {
        if (deniedMetrics != null && deniedMetrics.contains(metric)) {
            return false;
        }
        if (allowedMetrics != null && !allowedMetrics.isEmpty()) {
            return allowedMetrics.contains(metric);
        }
        return true;
    }

    public boolean isTagValueAllowed(String tagKey, String tagValue) {
        Set<String> deniedValues = deniedTags.get(tagKey);
        if (deniedValues != null && deniedValues.contains(tagValue)) {
            return false;
        }
        Set<String> allowedValues = allowedTags.get(tagKey);
        if (allowedValues != null && !allowedValues.isEmpty()) {
            return allowedValues.contains(tagValue);
        }
        return true;
    }

    public boolean isTagAccessRestricted(String tagKey) {
        Set<String> allowedValues = allowedTags.get(tagKey);
        return allowedValues != null && !allowedValues.isEmpty();
    }
}
