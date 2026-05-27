package com.tsdb.common.mask;

import com.tsdb.common.model.TimeSeriesPoint;
import com.tsdb.common.model.UnifiedQueryResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DataMaskingEngine {

    private static final Logger logger = LoggerFactory.getLogger(DataMaskingEngine.class);

    private final Map<String, DataMaskingRule> rules;
    private boolean enabled;

    public DataMaskingEngine() {
        this.rules = new ConcurrentHashMap<>();
        this.enabled = true;
    }

    public void addRule(DataMaskingRule rule) {
        rules.put(rule.getName(), rule);
        logger.info("Added data masking rule: {}", rule.getName());
    }

    public void removeRule(String ruleName) {
        rules.remove(ruleName);
        logger.info("Removed data masking rule: {}", ruleName);
    }

    public DataMaskingRule getRule(String ruleName) {
        return rules.get(ruleName);
    }

    public Collection<DataMaskingRule> getAllRules() {
        return rules.values();
    }

    public void clearRules() {
        rules.clear();
        logger.info("All data masking rules cleared");
    }

    public void applyMasking(UnifiedQueryResult result, String metric) {
        if (!enabled || rules.isEmpty()) {
            return;
        }

        if (result == null || result.getMergedPoints() == null) {
            return;
        }

        List<DataMaskingRule> applicableRules = findApplicableRules(metric);
        if (applicableRules.isEmpty()) {
            return;
        }

        int maskedCount = 0;
        for (TimeSeriesPoint point : result.getMergedPoints()) {
            if (applyMaskingToPoint(point, metric, applicableRules)) {
                maskedCount++;
            }
        }

        if (maskedCount > 0) {
            logger.debug("Applied data masking to {} points for metric {}", maskedCount, metric);
            result.getMetadata().put("maskingApplied", "true");
            result.getMetadata().put("maskedPoints", String.valueOf(maskedCount));
        }
    }

    private List<DataMaskingRule> findApplicableRules(String metric) {
        List<DataMaskingRule> applicable = new ArrayList<>();
        for (DataMaskingRule rule : rules.values()) {
            if (rule.matches(metric)) {
                applicable.add(rule);
            }
        }
        applicable.sort(new Comparator<DataMaskingRule>() {
            @Override
            public int compare(DataMaskingRule r1, DataMaskingRule r2) {
                return Integer.compare(r2.getPriority(), r1.getPriority());
            }
        });
        return applicable;
    }

    private boolean applyMaskingToPoint(TimeSeriesPoint point, String metric, List<DataMaskingRule> rules) {
        boolean masked = false;

        if (point.getValues() != null) {
            Map<String, Object> maskedValues = new HashMap<>(point.getValues());
            for (DataMaskingRule rule : rules) {
                if (rule.getFieldNames() == null || rule.getFieldNames().isEmpty()) {
                    continue;
                }
                for (String fieldName : rule.getFieldNames()) {
                    if (maskedValues.containsKey(fieldName) || matchWildcardField(rule.getFieldNames(), fieldName)) {
                        Object original = maskedValues.get(fieldName);
                        if (original != null) {
                            maskedValues.put(fieldName, rule.apply(original));
                            masked = true;
                        }
                    }
                }
            }
            point.setValues(maskedValues);
        }

        if (point.getTags() != null) {
            Map<String, String> maskedTags = new HashMap<>(point.getTags());
            for (DataMaskingRule rule : rules) {
                if (rule.getTagNames() == null || rule.getTagNames().isEmpty()) {
                    continue;
                }
                for (String tagName : rule.getTagNames()) {
                    if (maskedTags.containsKey(tagName) || matchWildcardField(rule.getTagNames(), tagName)) {
                        String original = maskedTags.get(tagName);
                        if (original != null) {
                            maskedTags.put(tagName, String.valueOf(rule.apply(original)));
                            masked = true;
                        }
                    }
                }
            }
            point.setTags(maskedTags);
        }

        return masked;
    }

    private boolean matchWildcardField(Set<String> patterns, String field) {
        for (String pattern : patterns) {
            if (pattern.contains("*") || pattern.contains("?")) {
                String regex = pattern.replace("*", ".*").replace("?", ".");
                if (field.matches(regex)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void addDefaultRules() {
        DataMaskingRule ipRule = new DataMaskingRule("ip-mask", DataMaskingRule.MaskType.MASK_PARTIAL, ".*");
        ipRule.setFieldNames(newHashSet("ip", "client_ip", "server_ip", "*ip*"));
        ipRule.addParam("keepStart", "3");
        ipRule.addParam("keepEnd", "3");
        ipRule.addParam("maskChar", "***");
        ipRule.setPriority(100);
        addRule(ipRule);

        DataMaskingRule emailRule = new DataMaskingRule("email-mask", DataMaskingRule.MaskType.MASK_PARTIAL, ".*");
        emailRule.setFieldNames(newHashSet("email", "user_email", "*email*"));
        emailRule.addParam("keepStart", "1");
        emailRule.addParam("keepEnd", "4");
        emailRule.addParam("maskChar", "***");
        emailRule.setPriority(100);
        addRule(emailRule);

        DataMaskingRule phoneRule = new DataMaskingRule("phone-mask", DataMaskingRule.MaskType.MASK_PARTIAL, ".*");
        phoneRule.setFieldNames(newHashSet("phone", "mobile", "tel", "*phone*"));
        phoneRule.addParam("keepStart", "3");
        phoneRule.addParam("keepEnd", "4");
        phoneRule.addParam("maskChar", "****");
        phoneRule.setPriority(100);
        addRule(phoneRule);

        DataMaskingRule userIdRule = new DataMaskingRule("userid-hash", DataMaskingRule.MaskType.HASH, ".*");
        userIdRule.setFieldNames(newHashSet("user_id", "uid", "account_id", "*user*id*"));
        userIdRule.addParam("algorithm", "MD5");
        userIdRule.setPriority(80);
        addRule(userIdRule);

        DataMaskingRule sensitiveValueRule = new DataMaskingRule("sensitive-value-round", DataMaskingRule.MaskType.ROUND, ".*sensitive.*");
        sensitiveValueRule.setFieldNames(newHashSet("value", "amount", "price"));
        sensitiveValueRule.addParam("precision", "-2");
        sensitiveValueRule.setPriority(90);
        addRule(sensitiveValueRule);

        DataMaskingRule locationRule = new DataMaskingRule("location-range", DataMaskingRule.MaskType.RANGE, ".*location.*|.*gps.*|.*position.*");
        locationRule.setFieldNames(newHashSet("lat", "latitude", "lon", "longitude", "x", "y"));
        locationRule.addParam("step", "100");
        locationRule.setPriority(70);
        addRule(locationRule);

        logger.info("Default data masking rules initialized");
    }

    private static java.util.Set<String> newHashSet(String... elements) {
        java.util.Set<String> set = new java.util.HashSet<>();
        for (String e : elements) {
            set.add(e);
        }
        return set;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        logger.info("Data masking engine {}abled", enabled ? "en" : "dis");
    }

    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("enabled", enabled);
        stats.put("totalRules", rules.size());
        stats.put("enabledRules", rules.values().stream().filter(DataMaskingRule::isEnabled).count());
        return stats;
    }
}
