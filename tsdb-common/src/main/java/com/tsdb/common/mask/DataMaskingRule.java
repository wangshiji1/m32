package com.tsdb.common.mask;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class DataMaskingRule {

    public enum MaskType {
        MASK_ALL,
        MASK_PARTIAL,
        REPLACE,
        HASH,
        ROUND,
        RANGE,
        NULLIFY,
        CUSTOM
    }

    private String name;
    private MaskType type;
    private String metricPattern;
    private transient Pattern compiledPattern;
    private Set<String> fieldNames;
    private Set<String> tagNames;
    private Map<String, String> params;
    private boolean enabled;
    private int priority;

    public DataMaskingRule() {
        this.fieldNames = new HashSet<>();
        this.tagNames = new HashSet<>();
        this.params = new HashMap<>();
        this.enabled = true;
        this.priority = 0;
    }

    public DataMaskingRule(String name, MaskType type, String metricPattern) {
        this();
        this.name = name;
        this.type = type;
        this.metricPattern = metricPattern;
    }

    public boolean matches(String metric) {
        if (!enabled || metric == null) {
            return false;
        }
        if (compiledPattern == null) {
            compiledPattern = Pattern.compile(metricPattern);
        }
        return compiledPattern.matcher(metric).matches();
    }

    public boolean shouldMaskField(String fieldName) {
        if (fieldNames == null || fieldNames.isEmpty()) {
            return true;
        }
        return fieldNames.contains(fieldName);
    }

    public boolean shouldMaskTag(String tagName) {
        if (tagNames == null || tagNames.isEmpty()) {
            return false;
        }
        return tagNames.contains(tagName);
    }

    public Object apply(Object value) {
        if (value == null) {
            return null;
        }

        switch (type) {
            case MASK_ALL:
                return maskAll(value);
            case MASK_PARTIAL:
                return maskPartial(value);
            case REPLACE:
                return replace(value);
            case HASH:
                return hash(value);
            case ROUND:
                return round(value);
            case RANGE:
                return range(value);
            case NULLIFY:
                return null;
            case CUSTOM:
                return customMask(value);
            default:
                return value;
        }
    }

    private Object maskAll(Object value) {
        return "***";
    }

    private Object maskPartial(Object value) {
        String str = String.valueOf(value);
        if (str.length() <= 4) {
            return "***";
        }
        int keepStart = getIntParam("keepStart", 1);
        int keepEnd = getIntParam("keepEnd", 1);
        String maskChar = getParam("maskChar", "*");

        if (keepStart + keepEnd >= str.length()) {
            return repeatString(maskChar, 3);
        }

        return str.substring(0, keepStart) +
               repeatString(maskChar, Math.min(str.length() - keepStart - keepEnd, 10)) +
               str.substring(str.length() - keepEnd);
    }

    private Object replace(Object value) {
        return getParam("replacement", "***");
    }

    private Object hash(Object value) {
        try {
            String str = String.valueOf(value);
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(str.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString().substring(0, Math.min(16, sb.length()));
        } catch (Exception e) {
            return "***";
        }
    }

    private Object round(Object value) {
        if (!(value instanceof Number)) {
            return value;
        }
        int precision = getIntParam("precision", 0);
        double num = ((Number) value).doubleValue();
        double factor = Math.pow(10, precision);
        return Math.round(num * factor) / factor;
    }

    private Object range(Object value) {
        if (!(value instanceof Number)) {
            return value;
        }
        double step = getDoubleParam("step", 100.0);
        double num = ((Number) value).doubleValue();
        return Math.floor(num / step) * step + "-" + (Math.floor(num / step) + 1) * step;
    }

    private Object customMask(Object value) {
        return value;
    }

    private String repeatString(String str, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append(str);
        }
        return sb.toString();
    }

    private String getParam(String key, String defaultValue) {
        return params != null ? (params.containsKey(key) ? params.get(key) : defaultValue) : defaultValue;
    }

    private int getIntParam(String key, int defaultValue) {
        try {
            String value = params.get(key);
            return value != null ? Integer.parseInt(value) : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private double getDoubleParam(String key, double defaultValue) {
        try {
            String value = params.get(key);
            return value != null ? Double.parseDouble(value) : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public MaskType getType() {
        return type;
    }

    public void setType(MaskType type) {
        this.type = type;
    }

    public String getMetricPattern() {
        return metricPattern;
    }

    public void setMetricPattern(String metricPattern) {
        this.metricPattern = metricPattern;
        this.compiledPattern = null;
    }

    public Set<String> getFieldNames() {
        return fieldNames;
    }

    public void setFieldNames(Set<String> fieldNames) {
        this.fieldNames = fieldNames;
    }

    public Set<String> getTagNames() {
        return tagNames;
    }

    public void setTagNames(Set<String> tagNames) {
        this.tagNames = tagNames;
    }

    public Map<String, String> getParams() {
        return params;
    }

    public void setParams(Map<String, String> params) {
        this.params = params;
    }

    public void addParam(String key, String value) {
        this.params.put(key, value);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }
}
