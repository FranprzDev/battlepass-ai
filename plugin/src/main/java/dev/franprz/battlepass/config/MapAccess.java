package dev.franprz.battlepass.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Small typed readers over plain nested maps.
 *
 * <p>The parsers work on {@code Map<String, Object>} rather than Bukkit sections so they can be
 * unit tested without a running server. Bukkit hands us the map through
 * {@code dev.franprz.battlepass.util.YamlMaps}.</p>
 */
public final class MapAccess {

    private MapAccess() {
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> section(Map<String, Object> root, String key) {
        if (root == null) {
            return Map.of();
        }
        Object value = root.get(key);
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }

    public static String string(Map<String, Object> root, String key, String fallback) {
        Object value = root == null ? null : root.get(key);
        if (value == null) {
            return fallback;
        }
        String text = String.valueOf(value);
        return text.isEmpty() ? fallback : text;
    }

    public static long longValue(Map<String, Object> root, String key, long fallback) {
        Object value = root == null ? null : root.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static double doubleValue(Map<String, Object> root, String key, double fallback) {
        Object value = root == null ? null : root.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static boolean bool(Map<String, Object> root, String key, boolean fallback) {
        Object value = root == null ? null : root.get(key);
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof String text) {
            return Boolean.parseBoolean(text.trim());
        }
        return fallback;
    }

    public static List<String> stringList(Map<String, Object> root, String key) {
        Object value = root == null ? null : root.get(key);
        if (value instanceof List<?> list) {
            List<String> out = new ArrayList<>(list.size());
            for (Object element : list) {
                if (element != null) {
                    out.add(String.valueOf(element).trim().toUpperCase(Locale.ROOT));
                }
            }
            return out;
        }
        if (value instanceof String text && !text.isBlank()) {
            List<String> out = new ArrayList<>();
            for (String part : text.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    out.add(trimmed.toUpperCase(Locale.ROOT));
                }
            }
            return out;
        }
        return List.of();
    }

    /** Reads a mapping of {@code name -> number}, preserving file order. */
    public static Map<String, Double> doubleMap(Map<String, Object> root, String key) {
        Map<String, Object> section = section(root, key);
        Map<String, Double> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : section.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Number number) {
                out.put(entry.getKey(), number.doubleValue());
            } else if (value instanceof String text) {
                try {
                    out.put(entry.getKey(), Double.parseDouble(text.trim()));
                } catch (NumberFormatException ignored) {
                    // invalid entry, skipped by the caller's validation
                }
            }
        }
        return out;
    }

    /** Reads a mapping of {@code level -> list} where the key is a level number. */
    public static Map<Integer, List<Object>> levelLists(Map<String, Object> root, String key) {
        Map<String, Object> section = section(root, key);
        Map<Integer, List<Object>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : section.entrySet()) {
            int level;
            try {
                level = Integer.parseInt(entry.getKey().trim());
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (entry.getValue() instanceof List<?> list) {
                out.put(level, new ArrayList<>(list));
            }
        }
        return out;
    }
}
