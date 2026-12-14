package dev.franprz.battlepass;

import dev.franprz.battlepass.config.LevelingSettings;
import dev.franprz.battlepass.config.ParseResult;
import dev.franprz.battlepass.config.SeasonParser;
import dev.franprz.battlepass.model.Mission;
import dev.franprz.battlepass.model.MissionType;
import dev.franprz.battlepass.model.ResetPeriod;
import dev.franprz.battlepass.model.Reward;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.model.Track;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeasonParserTest {

    private final LevelingSettings leveling = LevelingSettings.defaults();

    @Test
    void shippedSeasonParsesCleanly() {
        ParseResult<Season> result = SeasonParser.parse(
                YamlFixtures.load(YamlFixtures.resource("seasons/season-1.yml")), leveling);
        assertFalse(result.validation().hasErrors(), result.validation().describe());
        Season season = result.value();
        assertNotNull(season);
        assertEquals("season-1", season.id());
        assertEquals(8, season.missions().size());
        Mission mission = season.mission("daily_mine_64");
        assertEquals(MissionType.BLOCK_BREAK, mission.type());
        assertEquals(ResetPeriod.DAILY, mission.reset());
        assertEquals(64, mission.amount());
        assertTrue(mission.targets().contains("STONE"));
        assertEquals(2, season.rewards(Track.FREE, 1).size() + 1);
        assertEquals(1, season.rewards(Track.FREE, 2).size());
        assertEquals(1, season.rewards(Track.PREMIUM, 2).size());
    }

    @Test
    void minimalSeasonIsValid() {
        ParseResult<Season> result = SeasonParser.parse(
                YamlFixtures.load(YamlFixtures.example("season-minimal.yml")), leveling);
        assertFalse(result.validation().hasErrors(), result.validation().describe());
        assertEquals(1, result.value().missions().size());
    }

    @Test
    void aiGeneratedShapeIsValid() {
        ParseResult<Season> result = SeasonParser.parse(
                YamlFixtures.load(YamlFixtures.example("season-ai-generated.yml")), leveling);
        assertFalse(result.validation().hasErrors(), result.validation().describe());
        Season season = result.value();
        assertEquals("season-ai", season.id());
        assertEquals(2, season.missions().size());
        List<Reward> premium = season.rewards(Track.PREMIUM, 2);
        assertEquals(2, premium.size());
        assertEquals(Reward.Type.MONEY, premium.get(0).type());
        assertEquals(Reward.Type.COMMAND, premium.get(1).type());
        assertEquals("give {player} golden_apple 1", premium.get(1).command());
    }

    @Test
    void invalidSeasonReportsEveryProblem() {
        ParseResult<Season> result = SeasonParser.parse(
                YamlFixtures.load(YamlFixtures.example("season-invalid.yml")), leveling);
        assertTrue(result.validation().hasErrors());
        String described = result.validation().describe();
        assertTrue(described.contains("id"), described);
        assertTrue(described.contains("type"), described);
        assertTrue(described.contains("reset"), described);
        assertTrue(described.contains("amount"), described);
        assertTrue(described.contains("duplicate mission id"), described);
        assertTrue(described.contains("ITEM, COMMAND, PERMISSION or MONEY"), described);
        assertTrue(described.contains("level keys must be numbers"), described);
    }

    @Test
    void seasonLevelingOverridesConfigLeveling() {
        Map<String, Object> root = YamlFixtures.load(YamlFixtures.example("season-minimal.yml"));
        root.put("leveling", Map.of("formula", "linear", "base-xp", 500, "linear-increment", 250, "max-level", 20));
        ParseResult<Season> result = SeasonParser.parse(root, leveling);
        assertFalse(result.validation().hasErrors(), result.validation().describe());
        assertEquals(500, result.value().leveling().toCurve().xpForLevel(1));
        assertEquals(750, result.value().leveling().toCurve().xpForLevel(2));
        assertEquals(20, result.value().leveling().maxLevel());
    }

    @Test
    void unknownTargetsOnUntargetableTypeWarns() {
        Map<String, Object> root = YamlFixtures.load(YamlFixtures.example("season-minimal.yml"));
        root.put("missions", List.of(Map.of(
                "id", "daily_fish",
                "type", "FISH_CATCH",
                "reset", "DAILY",
                "amount", 3,
                "xp", 10,
                "targets", List.of("SALMON"))));
        ParseResult<Season> result = SeasonParser.parse(root, leveling);
        assertFalse(result.validation().hasErrors());
        assertFalse(result.validation().warnings().isEmpty());
    }
}
