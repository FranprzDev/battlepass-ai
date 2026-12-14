package dev.franprz.battlepass.config;

import dev.franprz.battlepass.model.Mission;
import dev.franprz.battlepass.model.MissionType;
import dev.franprz.battlepass.model.ResetPeriod;
import dev.franprz.battlepass.model.Reward;
import dev.franprz.battlepass.model.Season;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses one season file ({@code seasons/<id>.yml}) into a {@link Season}.
 *
 * <p>This is the contract the MCP server writes against. Both sides are covered by the fixture
 * files in {@code schema/examples/}, which the JUnit suite and the MCP test suite both load.</p>
 */
public final class SeasonParser {

    public static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    private SeasonParser() {
    }

    public static ParseResult<Season> parse(Map<String, Object> root, LevelingSettings fallbackLeveling) {
        ValidationResult validation = new ValidationResult();
        if (root == null || root.isEmpty()) {
            validation.error("", "season file is empty");
            return new ParseResult<>(null, validation);
        }

        String id = MapAccess.string(root, "id", "").trim();
        if (!ID_PATTERN.matcher(id).matches()) {
            validation.error("id", "must match [a-z0-9][a-z0-9_-]{0,63}");
        }
        String name = MapAccess.string(root, "name", id);
        String description = MapAccess.string(root, "description", "");

        Instant startsAt = parseInstant(root, "starts", validation);
        Instant endsAt = parseInstant(root, "ends", validation);
        if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
            validation.error("ends", "must be after 'starts'");
        }

        LevelingSettings leveling = SettingsParser.parseLeveling(
                MapAccess.section(root, "leveling"), fallbackLeveling, validation, "leveling");

        Map<String, Mission> missions = new LinkedHashMap<>();
        Object rawMissions = root.get("missions");
        if (rawMissions instanceof List<?> list) {
            int index = 0;
            for (Object element : list) {
                if (!(element instanceof Map<?, ?> missionMapRaw)) {
                    validation.error("missions[" + index + "]", "must be a mapping");
                    index++;
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> missionMap = (Map<String, Object>) missionMapRaw;
                Mission mission = parseMission(missionMap, "missions[" + index + "]", validation);
                if (mission != null) {
                    if (missions.containsKey(mission.id())) {
                        validation.error("missions[" + index + "].id", "duplicate mission id '" + mission.id() + "'");
                    } else {
                        missions.put(mission.id(), mission);
                    }
                }
                index++;
            }
        } else if (rawMissions != null) {
            validation.error("missions", "must be a list");
        }

        Map<String, Object> rewardsRoot = MapAccess.section(root, "rewards");
        Map<Integer, List<Reward>> free = parseRewards(MapAccess.section(rewardsRoot, "free"), "rewards.free",
                leveling.maxLevel(), validation);
        Map<Integer, List<Reward>> premium = parseRewards(MapAccess.section(rewardsRoot, "premium"),
                "rewards.premium", leveling.maxLevel(), validation);

        Season season = new Season(id, name, description, startsAt, endsAt, leveling, missions, free, premium);
        return new ParseResult<>(season, validation);
    }

    private static Mission parseMission(Map<String, Object> map, String path, ValidationResult validation) {
        String id = MapAccess.string(map, "id", "").trim();
        if (!ID_PATTERN.matcher(id).matches()) {
            validation.error(path + ".id", "must match [a-z0-9][a-z0-9_-]{0,63}");
        }
        MissionType type = MissionType.parse(MapAccess.string(map, "type", ""));
        if (type == null) {
            validation.error(path + ".type", "unknown mission type '" + MapAccess.string(map, "type", "") + "'");
        }
        ResetPeriod reset = ResetPeriod.parse(MapAccess.string(map, "reset", "SEASONAL"));
        if (reset == null) {
            validation.error(path + ".reset", "must be DAILY, WEEKLY or SEASONAL");
        }
        long amount = MapAccess.longValue(map, "amount", 0L);
        if (amount <= 0) {
            validation.error(path + ".amount", "must be greater than 0");
        }
        long xp = MapAccess.longValue(map, "xp", 0L);
        if (xp < 0) {
            validation.error(path + ".xp", "must be 0 or higher");
        }
        List<String> targets = MapAccess.stringList(map, "targets");
        if (!targets.isEmpty() && type != null && !type.targetable()) {
            validation.warning(path + ".targets", type + " missions ignore targets; every occurrence counts");
            targets = List.of();
        }
        String name = MapAccess.string(map, "name", id);
        String description = MapAccess.string(map, "description", "");
        String icon = MapAccess.string(map, "icon", "");

        if (type == null || reset == null || amount <= 0) {
            return null;
        }
        return new Mission(id, name, description, type, reset, amount, xp, targets, icon);
    }

    private static Map<Integer, List<Reward>> parseRewards(Map<String, Object> section, String path,
                                                           int maxLevel, ValidationResult validation) {
        Map<Integer, List<Reward>> out = new LinkedHashMap<>();
        Set<Integer> seen = new LinkedHashSet<>();
        for (Map.Entry<String, Object> entry : section.entrySet()) {
            int level;
            try {
                level = Integer.parseInt(entry.getKey().trim());
            } catch (NumberFormatException ex) {
                validation.error(path + "." + entry.getKey(), "level keys must be numbers");
                continue;
            }
            if (!seen.add(level)) {
                validation.error(path + "." + level, "duplicate level");
            }
            if (level < 1) {
                validation.error(path + "." + level, "levels start at 1");
                continue;
            }
            if (level > maxLevel) {
                validation.warning(path + "." + level,
                        "level " + level + " is above max-level " + maxLevel + " and can never be claimed");
            }
            if (!(entry.getValue() instanceof List<?> list)) {
                validation.error(path + "." + level, "must be a list of rewards");
                continue;
            }
            List<Reward> rewards = new ArrayList<>();
            int index = 0;
            for (Object element : list) {
                if (!(element instanceof Map<?, ?> rewardMapRaw)) {
                    validation.error(path + "." + level + "[" + index + "]", "must be a mapping");
                    index++;
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> rewardMap = (Map<String, Object>) rewardMapRaw;
                Reward reward = parseReward(rewardMap, path + "." + level + "[" + index + "]", validation);
                if (reward != null) {
                    rewards.add(reward);
                }
                index++;
            }
            out.put(level, rewards);
        }
        return out;
    }

    private static Reward parseReward(Map<String, Object> map, String path, ValidationResult validation) {
        Reward.Type type = Reward.parseType(MapAccess.string(map, "type", ""));
        if (type == null) {
            validation.error(path + ".type", "must be ITEM, COMMAND, PERMISSION or MONEY");
            return null;
        }
        switch (type) {
            case ITEM -> {
                String material = MapAccess.string(map, "material", "").trim().toUpperCase(Locale.ROOT);
                if (material.isEmpty()) {
                    validation.error(path + ".material", "ITEM rewards need a material");
                    return null;
                }
                int amount = (int) MapAccess.longValue(map, "amount", 1L);
                if (amount < 1 || amount > 6400) {
                    validation.error(path + ".amount", "must be between 1 and 6400");
                    return null;
                }
                return Reward.item(material, amount, MapAccess.string(map, "name", null));
            }
            case COMMAND -> {
                String command = MapAccess.string(map, "command", "").trim();
                if (command.isEmpty()) {
                    validation.error(path + ".command", "COMMAND rewards need a command");
                    return null;
                }
                if (command.startsWith("/")) {
                    validation.warning(path + ".command", "commands run without a leading slash; it was stripped");
                    command = command.substring(1);
                }
                Reward.Runner runner = Reward.parseRunner(MapAccess.string(map, "as", "CONSOLE"));
                return Reward.command(command, runner);
            }
            case PERMISSION -> {
                String permission = MapAccess.string(map, "permission", "").trim();
                if (permission.isEmpty()) {
                    validation.error(path + ".permission", "PERMISSION rewards need a permission node");
                    return null;
                }
                int duration = (int) MapAccess.longValue(map, "duration-days", 0L);
                if (duration < 0) {
                    validation.error(path + ".duration-days", "must be 0 (permanent) or a positive number of days");
                    return null;
                }
                return Reward.permission(permission, duration);
            }
            case MONEY -> {
                int amount = (int) MapAccess.longValue(map, "amount", 0L);
                if (amount <= 0) {
                    validation.error(path + ".amount", "MONEY rewards need a positive amount");
                    return null;
                }
                return Reward.money(amount);
            }
            default -> {
                return null;
            }
        }
    }

    private static Instant parseInstant(Map<String, Object> root, String key, ValidationResult validation) {
        Object raw = root.get(key);
        if (raw == null) {
            return null;
        }
        if (raw instanceof java.util.Date date) {
            // SnakeYAML turns unquoted ISO timestamps into Date objects.
            return date.toInstant();
        }
        String text = String.valueOf(raw).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay().toInstant(ZoneOffset.UTC);
            }
            return Instant.parse(text);
        } catch (DateTimeParseException ex) {
            validation.error(key, "must be ISO-8601 like 2026-12-01T00:00:00Z or a date like 2026-12-01");
            return null;
        }
    }
}
