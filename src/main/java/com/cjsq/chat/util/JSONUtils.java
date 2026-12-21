package com.cjsq.chat.util;

import java.io.IOException;
import java.util.Map;

import com.cjsq.chat.commons.utils.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * 与 wuwu-manage 用法一致的 JSON 解析工具，供 Controller 使用 JSONUtils.json2Map(info)、getInteger(json, "id")。
 * <p>
 * 内部委托给公共的 {@link JsonUtils}，保证全局 JSON 行为一致。
 */
public final class JSONUtils {

    private JSONUtils() {
    }

    public static JsonNode getJsonNode(String json) {
        return JsonUtils.readTree(json);
    }

    public static Map<String, Object> json2Map(String json) throws IOException {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        return JsonUtils.toMap(json);
    }

    public static String getString(JsonNode node, String field) {
        if (node != null && node.has(field) && !node.get(field).isNull()) {
            return node.get(field).asText();
        }
        return null;
    }

    public static String getString(JsonNode node, String field, String defaultValue) {
        String s = getString(node, field);
        return s != null && !s.isEmpty() ? s : defaultValue;
    }

    public static Integer getInteger(JsonNode node, String field) {
        if (node != null && node.has(field) && !node.get(field).isNull()) {
            return node.get(field).asInt();
        }
        return null;
    }

    public static Integer getInteger(JsonNode node, String field, Integer defaultValue) {
        Integer v = getInteger(node, field);
        return v != null ? v : defaultValue;
    }
}
