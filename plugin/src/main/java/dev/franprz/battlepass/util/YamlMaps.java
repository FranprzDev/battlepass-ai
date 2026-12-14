package dev.franprz.battlepass.util;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Turns a Bukkit {@link ConfigurationSection} into plain maps for the parsers. */
public final class YamlMaps {

    private YamlMaps() {
    }

    public static Map<String, Object> toMap(ConfigurationSection section) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (section == null) {
            return out;
        }
        for (String key : section.getKeys(false)) {
            out.put(key, convert(section.get(key)));
        }
        return out;
    }

    private static Object convert(Object value) {
        if (value instanceof ConfigurationSection child) {
            return toMap(child);
        }
        if (value instanceof List<?> list) {
            List<Object> converted = new ArrayList<>(list.size());
            for (Object element : list) {
                converted.add(convert(element));
            }
            return converted;
        }
        return value;
    }
}
