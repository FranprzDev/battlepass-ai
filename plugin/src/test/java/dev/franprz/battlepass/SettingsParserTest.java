package dev.franprz.battlepass;

import dev.franprz.battlepass.config.ParseResult;
import dev.franprz.battlepass.config.PluginSettings;
import dev.franprz.battlepass.config.SettingsParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsParserTest {

    @Test
    void shippedConfigParsesCleanly() {
        ParseResult<PluginSettings> result = SettingsParser.parse(
                YamlFixtures.load(YamlFixtures.resource("config.yml")));
        assertFalse(result.validation().hasErrors(), result.validation().describe());
        PluginSettings settings = result.value();
        assertNotNull(settings);
        assertEquals(PluginSettings.StorageType.YAML, settings.storageType());
        assertEquals("season-1", settings.activeSeason());
        assertTrue(settings.action("block-break").enabled());
        assertEquals(8.0, settings.action("fish-catch").xp());
        assertEquals(2.0, settings.action("playtime").xpPerMinute());
        assertEquals(1.5, settings.permissionMultipliers().get("battlepass.multiplier.mvp"));
        assertEquals(50, settings.leveling().maxLevel());
    }

    @Test
    void invalidConfigIsRejected() {
        ParseResult<PluginSettings> result = SettingsParser.parse(
                YamlFixtures.load(YamlFixtures.example("config-invalid.yml")));
        assertTrue(result.validation().hasErrors());
        String described = result.validation().describe();
        assertTrue(described.contains("storage.type"), described);
        assertTrue(described.contains("formula"), described);
        assertTrue(described.contains("base-xp"), described);
        assertTrue(described.contains("growth"), described);
        assertTrue(described.contains("max-level"), described);
        assertTrue(described.contains("save-interval-seconds"), described);
    }

    @Test
    void missingActionsFallBackToDefaults() {
        ParseResult<PluginSettings> result = SettingsParser.parse(
                YamlFixtures.load(YamlFixtures.example("season-minimal.yml")));
        // A season file is not a config, so the storage/leveling defaults still apply.
        PluginSettings settings = result.value();
        assertNotNull(settings);
        assertEquals(PluginSettings.StorageType.YAML, settings.storageType());
        assertEquals(7, settings.actions().size());
    }
}
