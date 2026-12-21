package com.cjsq.chat.util;

import java.util.Map;

/**
 * 从 Map（如 JSONUtils.json2Map(info)）安全取参，用法与 MapUtils 一致
 */
public final class MapParamUtil {

    private MapParamUtil() {
    }

    public static String getString(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object v = map.get(key);
        return v != null ? v.toString().trim() : null;
    }

    public static String getString(Map<String, Object> map, String key, String defaultValue) {
        String s = getString(map, key);
        return (s != null && !s.isEmpty()) ? s : defaultValue;
    }

    public static Integer getInteger(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object v = map.get(key);
        if (v == null || "".equals(v.toString())) return null;
        if (v instanceof Number) return ((Number) v).intValue();
        try {
            return Integer.parseInt(v.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Integer getInteger(Map<String, Object> map, String key, Integer defaultValue) {
        Integer i = getInteger(map, key);
        return i != null ? i : defaultValue;
    }

    @SuppressWarnings("unchecked")
    public static <T> T getObject(Map<String, Object> map, String key) {
        if (map == null) return null;
        return (T) map.get(key);
    }
}
