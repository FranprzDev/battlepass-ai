package dev.franprz.battlepass.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;

/** Legacy {@code &}-code text to Adventure components. */
public final class Text {

    private Text() {
    }

    public static Component c(String legacy) {
        if (legacy == null) {
            return Component.empty();
        }
        return LegacyComponentSerializer.legacyAmpersand().deserialize(legacy);
    }

    public static List<Component> lore(List<String> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(c(line));
        }
        return out;
    }

    /** Replaces {@code {key}} placeholders in one pass. */
    public static String fill(String template, String... pairs) {
        if (template == null) {
            return "";
        }
        String out = template;
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            out = out.replace("{" + pairs[index] + "}", pairs[index + 1]);
        }
        return out;
    }
}
