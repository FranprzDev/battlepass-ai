import {
  ACTION_KEYS,
  ID_PATTERN,
  Issue,
  MISSION_TYPES,
  Mission,
  RESET_PERIODS,
  REWARD_TYPES,
  Reward,
  TRACKS,
  UNTARGETABLE,
  isRecord,
} from './types.js';

/**
 * Validation that mirrors the plugin's parsers.
 *
 * The plugin is still the final gate: it refuses to load a file with errors and keeps the previous
 * config. Running the same rules here means the MCP server never writes a file the plugin would
 * reject, and the AI gets the reason before anything changes on disk.
 */

export function hasErrors(issues: Issue[]): boolean {
  return issues.some((issue) => issue.severity === 'error');
}

function error(path: string, message: string): Issue {
  return { severity: 'error', path, message };
}

function warning(path: string, message: string): Issue {
  return { severity: 'warning', path, message };
}

function isIsoDate(value: unknown): boolean {
  if (typeof value === 'string') {
    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return !Number.isNaN(Date.parse(`${value}T00:00:00Z`));
    }
    return !Number.isNaN(Date.parse(value));
  }
  return value instanceof Date && !Number.isNaN(value.getTime());
}

export function validateMission(mission: unknown, path = 'mission'): Issue[] {
  const issues: Issue[] = [];
  if (!isRecord(mission)) {
    return [error(path, 'must be an object')];
  }
  const id = mission.id;
  if (typeof id !== 'string' || !ID_PATTERN.test(id)) {
    issues.push(error(`${path}.id`, 'must match [a-z0-9][a-z0-9_-]{0,63}'));
  }
  if (typeof mission.type !== 'string' || !MISSION_TYPES.includes(mission.type as never)) {
    issues.push(error(`${path}.type`, `must be one of ${MISSION_TYPES.join(', ')}`));
  }
  if (typeof mission.reset !== 'string' || !RESET_PERIODS.includes(mission.reset as never)) {
    issues.push(error(`${path}.reset`, `must be one of ${RESET_PERIODS.join(', ')}`));
  }
  if (typeof mission.amount !== 'number' || !Number.isInteger(mission.amount) || mission.amount <= 0) {
    issues.push(error(`${path}.amount`, 'must be a whole number greater than 0'));
  }
  if (mission.xp !== undefined && (typeof mission.xp !== 'number' || mission.xp < 0)) {
    issues.push(error(`${path}.xp`, 'must be 0 or higher'));
  }
  if (mission.targets !== undefined) {
    if (!Array.isArray(mission.targets) || mission.targets.some((t) => typeof t !== 'string')) {
      issues.push(error(`${path}.targets`, 'must be a list of material or entity names'));
    } else if (
      mission.targets.length > 0 &&
      typeof mission.type === 'string' &&
      UNTARGETABLE.has(mission.type as never)
    ) {
      issues.push(warning(`${path}.targets`, `${mission.type} missions ignore targets`));
    }
  }
  if (mission.name !== undefined && typeof mission.name !== 'string') {
    issues.push(error(`${path}.name`, 'must be a string'));
  }
  return issues;
}

export function validateReward(reward: unknown, path = 'reward'): Issue[] {
  const issues: Issue[] = [];
  if (!isRecord(reward)) {
    return [error(path, 'must be an object')];
  }
  if (typeof reward.type !== 'string' || !REWARD_TYPES.includes(reward.type as never)) {
    return [error(`${path}.type`, `must be one of ${REWARD_TYPES.join(', ')}`)];
  }
  switch (reward.type) {
    case 'ITEM': {
      if (typeof reward.material !== 'string' || reward.material.trim() === '') {
        issues.push(error(`${path}.material`, 'ITEM rewards need a material'));
      }
      const amount = reward.amount ?? 1;
      if (typeof amount !== 'number' || !Number.isInteger(amount) || amount < 1 || amount > 6400) {
        issues.push(error(`${path}.amount`, 'must be a whole number between 1 and 6400'));
      }
      break;
    }
    case 'COMMAND': {
      if (typeof reward.command !== 'string' || reward.command.trim() === '') {
        issues.push(error(`${path}.command`, 'COMMAND rewards need a command'));
      }
      if (reward.as !== undefined && reward.as !== 'CONSOLE' && reward.as !== 'PLAYER') {
        issues.push(error(`${path}.as`, 'must be CONSOLE or PLAYER'));
      }
      break;
    }
    case 'PERMISSION': {
      if (typeof reward.permission !== 'string' || reward.permission.trim() === '') {
        issues.push(error(`${path}.permission`, 'PERMISSION rewards need a permission node'));
      }
      const duration = reward['duration-days'];
      if (duration !== undefined && (typeof duration !== 'number' || duration < 0)) {
        issues.push(error(`${path}.duration-days`, 'must be 0 (permanent) or a positive number of days'));
      }
      break;
    }
    case 'MONEY': {
      if (typeof reward.amount !== 'number' || !Number.isInteger(reward.amount) || reward.amount <= 0) {
        issues.push(error(`${path}.amount`, 'MONEY rewards need a positive amount'));
      }
      break;
    }
  }
  return issues;
}

export function validateSeason(season: unknown): Issue[] {
  const issues: Issue[] = [];
  if (!isRecord(season)) {
    return [error('', 'season file must be a mapping')];
  }
  if (typeof season.id !== 'string' || !ID_PATTERN.test(season.id)) {
    issues.push(error('id', 'must match [a-z0-9][a-z0-9_-]{0,63}'));
  }
  if (season.starts !== undefined && !isIsoDate(season.starts)) {
    issues.push(error('starts', 'must be an ISO-8601 timestamp such as 2026-12-01T00:00:00Z'));
  }
  if (season.ends !== undefined && !isIsoDate(season.ends)) {
    issues.push(error('ends', 'must be an ISO-8601 timestamp such as 2026-12-01T00:00:00Z'));
  }
  if (isIsoDate(season.starts) && isIsoDate(season.ends)) {
    const starts = new Date(season.starts as string).getTime();
    const ends = new Date(season.ends as string).getTime();
    if (ends <= starts) {
      issues.push(error('ends', "must be after 'starts'"));
    }
  }

  const missions = season.missions;
  if (missions !== undefined) {
    if (!Array.isArray(missions)) {
      issues.push(error('missions', 'must be a list'));
    } else {
      const seen = new Set<string>();
      missions.forEach((mission, index) => {
        issues.push(...validateMission(mission, `missions[${index}]`));
        if (isRecord(mission) && typeof mission.id === 'string') {
          if (seen.has(mission.id)) {
            issues.push(error(`missions[${index}].id`, `duplicate mission id '${mission.id}'`));
          }
          seen.add(mission.id);
        }
      });
    }
  }

  const rewards = season.rewards;
  if (rewards !== undefined) {
    if (!isRecord(rewards)) {
      issues.push(error('rewards', 'must be a mapping with free and premium tracks'));
    } else {
      for (const key of Object.keys(rewards)) {
        if (!TRACKS.includes(key as never)) {
          issues.push(error(`rewards.${key}`, `unknown track, use ${TRACKS.join(' or ')}`));
          continue;
        }
        const track = rewards[key];
        if (!isRecord(track)) {
          issues.push(error(`rewards.${key}`, 'must be a mapping of level to rewards'));
          continue;
        }
        for (const [levelKey, list] of Object.entries(track)) {
          const level = Number(levelKey);
          if (!Number.isInteger(level)) {
            issues.push(error(`rewards.${key}.${levelKey}`, 'level keys must be numbers'));
            continue;
          }
          if (level < 1) {
            issues.push(error(`rewards.${key}.${levelKey}`, 'levels start at 1'));
            continue;
          }
          if (!Array.isArray(list)) {
            issues.push(error(`rewards.${key}.${levelKey}`, 'must be a list of rewards'));
            continue;
          }
          list.forEach((reward, index) => {
            issues.push(...validateReward(reward, `rewards.${key}.${levelKey}[${index}]`));
          });
        }
      }
    }
  }

  if (season.leveling !== undefined) {
    issues.push(...validateLeveling(season.leveling, 'leveling'));
  }
  return issues;
}

export function validateLeveling(leveling: unknown, path = 'leveling'): Issue[] {
  const issues: Issue[] = [];
  if (leveling === undefined || leveling === null) {
    return issues;
  }
  if (!isRecord(leveling)) {
    return [error(path, 'must be a mapping')];
  }
  if (
    leveling.formula !== undefined &&
    leveling.formula !== 'exponential' &&
    leveling.formula !== 'linear'
  ) {
    issues.push(error(`${path}.formula`, "must be 'exponential' or 'linear'"));
  }
  if (leveling['base-xp'] !== undefined && (typeof leveling['base-xp'] !== 'number' || leveling['base-xp'] <= 0)) {
    issues.push(error(`${path}.base-xp`, 'must be greater than 0'));
  }
  if (leveling.growth !== undefined && (typeof leveling.growth !== 'number' || leveling.growth < 1)) {
    issues.push(error(`${path}.growth`, 'must be 1.0 or higher'));
  }
  if (
    leveling['linear-increment'] !== undefined &&
    (typeof leveling['linear-increment'] !== 'number' || leveling['linear-increment'] < 0)
  ) {
    issues.push(error(`${path}.linear-increment`, 'must be 0 or higher'));
  }
  if (leveling['max-level'] !== undefined) {
    const max = leveling['max-level'];
    if (typeof max !== 'number' || !Number.isInteger(max) || max < 2) {
      issues.push(error(`${path}.max-level`, 'must be a whole number of at least 2'));
    } else if (max > 500) {
      issues.push(warning(`${path}.max-level`, 'levels above 500 make the GUI very long'));
    }
  }
  return issues;
}

export function validateConfig(config: unknown): Issue[] {
  const issues: Issue[] = [];
  if (!isRecord(config)) {
    return [error('', 'config.yml must be a mapping')];
  }
  const storage = config.storage;
  if (storage !== undefined) {
    if (!isRecord(storage)) {
      issues.push(error('storage', 'must be a mapping'));
    } else {
      if (storage.type !== undefined && storage.type !== 'yaml' && storage.type !== 'sqlite') {
        issues.push(error('storage.type', "must be 'yaml' or 'sqlite'"));
      }
      if (
        storage['save-interval-seconds'] !== undefined &&
        (typeof storage['save-interval-seconds'] !== 'number' || storage['save-interval-seconds'] < 30)
      ) {
        issues.push(error('storage.save-interval-seconds', 'must be at least 30 seconds'));
      }
    }
  }
  if (config.leveling !== undefined) {
    issues.push(...validateLeveling(config.leveling));
  }
  const xp = config.xp;
  if (xp !== undefined) {
    if (!isRecord(xp)) {
      issues.push(error('xp', 'must be a mapping'));
    } else {
      const actions = xp.actions;
      if (actions !== undefined) {
        if (!isRecord(actions)) {
          issues.push(error('xp.actions', 'must be a mapping'));
        } else {
          for (const key of Object.keys(actions)) {
            if (!ACTION_KEYS.includes(key as never)) {
              issues.push(warning(`xp.actions.${key}`, `unknown action, ignored (known: ${ACTION_KEYS.join(', ')})`));
            }
          }
          for (const key of ACTION_KEYS) {
            const action = actions[key];
            if (action === undefined) continue;
            if (!isRecord(action)) {
              issues.push(error(`xp.actions.${key}`, 'must be a mapping'));
              continue;
            }
            if (action.xp !== undefined && (typeof action.xp !== 'number' || action.xp < 0)) {
              issues.push(error(`xp.actions.${key}.xp`, 'must be 0 or higher'));
            }
            if (
              action['xp-per-minute'] !== undefined &&
              (typeof action['xp-per-minute'] !== 'number' || action['xp-per-minute'] < 0)
            ) {
              issues.push(error(`xp.actions.${key}.xp-per-minute`, 'must be 0 or higher'));
            }
            if (
              action['cooldown-seconds'] !== undefined &&
              (typeof action['cooldown-seconds'] !== 'number' || action['cooldown-seconds'] < 0)
            ) {
              issues.push(error(`xp.actions.${key}.cooldown-seconds`, 'must be 0 or higher'));
            }
          }
        }
      }
      const multipliers = xp.multipliers;
      if (multipliers !== undefined) {
        if (!isRecord(multipliers)) {
          issues.push(error('xp.multipliers', 'must be a mapping'));
        } else {
          if (
            multipliers.global !== undefined &&
            (typeof multipliers.global !== 'number' || multipliers.global <= 0)
          ) {
            issues.push(error('xp.multipliers.global', 'must be greater than 0'));
          }
          const permissions = multipliers.permissions;
          if (permissions !== undefined && !isRecord(permissions)) {
            issues.push(error('xp.multipliers.permissions', 'must be a mapping of permission to multiplier'));
          }
        }
      }
    }
  }
  const gui = config.gui;
  if (gui !== undefined) {
    if (!isRecord(gui)) {
      issues.push(error('gui', 'must be a mapping'));
    } else if (gui.rows !== undefined) {
      const rows = gui.rows;
      if (typeof rows !== 'number' || !Number.isInteger(rows) || rows < 1 || rows > 6) {
        issues.push(error('gui.rows', 'must be a whole number between 1 and 6'));
      }
    }
  }
  const season = config.season;
  if (season !== undefined && isRecord(season) && season.active !== undefined) {
    if (typeof season.active !== 'string' || !ID_PATTERN.test(season.active)) {
      issues.push(error('season.active', 'must match [a-z0-9][a-z0-9_-]{0,63}'));
    }
  }
  return issues;
}

export function assertMissionShape(mission: Mission): Issue[] {
  return validateMission(mission);
}

export function assertRewardShape(reward: Reward): Issue[] {
  return validateReward(reward);
}
