package com.instancescale.common.whitelist;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 白名单路径列表与 JSON 字符串数组的互转。
 * <p>序列化失败抛出 {@link IllegalStateException}。读到非法 JSON 时记日志并跳过，不抛给调用方。
 * 空白项丢弃。工具类，不可实例化。</p>
 */
@Slf4j
public final class WhitelistPathListJsonCodec {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final TypeReference<List<String>> LIST_STRING = new TypeReference<List<String>>() {};

    private WhitelistPathListJsonCodec() {}

    public static String serializePaths(Collection<String> paths) {
        try {
            return MAPPER.writeValueAsString(paths);
        } catch (Exception e) {
            throw new IllegalStateException("Whitelist path JSON serialization failed", e);
        }
    }

    public static List<String> deserializePaths(String json) {
        try {
            List<String> list = MAPPER.readValue(json, LIST_STRING);
            if (list == null) {
                return new ArrayList<>();
            }
            List<String> result = new ArrayList<>();
            for (String p : list) {
                if (p != null && !p.trim().isEmpty()) {
                    result.add(p.trim());
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("[whitelist] invalid JSON path list: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    public static void addPathsFromStoredValue(Object rawValue, List<String> sink) {
        if (!(rawValue instanceof String)) {
            return;
        }
        String value = (String) rawValue;
        try {
            List<String> list = MAPPER.readValue(value, LIST_STRING);
            if (list == null) {
                return;
            }
            for (String p : list) {
                if (p != null && !p.trim().isEmpty()) {
                    sink.add(p.trim());
                }
            }
        } catch (Exception e) {
            log.warn("[whitelist] invalid JSON path list in redis value, skip: {}", e.getMessage());
        }
    }
}
