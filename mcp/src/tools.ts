import { Document, isMap, isSeq, YAMLSeq } from 'yaml';
import { Workspace } from './workspace.js';
import {
  ACTION_KEYS,
  Issue,
  Mission,
  Reward,
  TRACKS,
  Track,
  isRecord,
} from './types.js';
import {
  hasErrors,
  validateConfig,
  validateMission,
  validateReward,
  validateSeason,
} from './validate.js';

/** Every tool returns this shape: ok plus either the new state or the issues that blocked it. */
export interface ToolOutcome {
  ok: boolean;
  message?: string;
  issues?: Issue[];
  [key: string]: unknown;
}

function fail(message: string, issues: Issue[] = []): ToolOutcome {
  return { ok: false, message, issues };
}

function requireSeasonId(ws: Workspace, seasonId?: string): string {
  const id = seasonId ?? ws.activeSeasonId();
  if (!id) {
    throw new Error('no active season: set season.active in config.yml or pass seasonId');
  }
  if (!ws.listSeasonIds().includes(id)) {
    throw new Error(`season '${id}' does not exist; known seasons: ${ws.listSeasonIds().join(', ') || 'none'}`);
  }
  return id;
}

function ensureSeq(doc: Document, path: (string | number)[]): YAMLSeq {
  if (!isSeq(doc.getIn(path))) {
    // createNode([]) builds a real YAMLSeq; a plain [] is stored as a JS array,
    // which has no items/add and breaks the first write to an empty list.
    doc.setIn(path, doc.createNode([]));
  }
  return doc.getIn(path) as YAMLSeq;
}

function missionIndex(doc: Document, id: string): number {
  const missions = doc.getIn(['missions']);
  if (!isSeq(missions)) {
    return -1;
  }
  return missions.items.findIndex((item) => isMap(item) && item.get('id') === id);
}

function normalizeMission(input: Record<string, unknown>): Mission {
  const targets = Array.isArray(input.targets)
    ? (input.targets as unknown[]).map((target) => String(target).toUpperCase())
    : [];
  const mission: Mission = {
    id: String(input.id ?? '').trim(),
    name: String(input.name ?? input.id ?? ''),
    description: String(input.description ?? ''),
    type: String(input.type ?? '').toUpperCase() as Mission['type'],
    reset: String(input.reset ?? 'SEASONAL').toUpperCase() as Mission['reset'],
    amount: Number(input.amount ?? 0),
    xp: Number(input.xp ?? 0),
  };
  if (targets.length > 0) {
    mission.targets = targets;
  }
  if (typeof input.icon === 'string' && input.icon.trim() !== '') {
    mission.icon = input.icon.trim().toUpperCase();
  }
  return mission;
}

function normalizeReward(input: Record<string, unknown>): Reward {
  const type = String(input.type ?? '').toUpperCase() as Reward['type'];
  switch (type) {
    case 'ITEM':
      return {
        type,
        material: String(input.material ?? '').toUpperCase(),
        amount: Number(input.amount ?? 1),
        ...(typeof input.name === 'string' ? { name: input.name } : {}),
      };
    case 'COMMAND':
      return {
        type,
        command: String(input.command ?? '').replace(/^\//, ''),
        as: input.as === 'PLAYER' ? 'PLAYER' : 'CONSOLE',
      };
    case 'PERMISSION':
      return {
        type,
        permission: String(input.permission ?? ''),
        ...(input['duration-days'] !== undefined ? { 'duration-days': Number(input['duration-days']) } : {}),
      };
    case 'MONEY':
      return { type, amount: Number(input.amount ?? 0) };
    default:
      return { type, material: '', amount: 0 } as Reward;
  }
}

function trackOf(raw: string | undefined): Track {
  const track = (raw ?? 'free').toLowerCase();
  if (!TRACKS.includes(track as never)) {
    throw new Error(`track must be 'free' or 'premium', got '${raw}'`);
  }
  return track as Track;
}

// ------------------------------------------------------------------ reads

export function getConfigSummary(ws: Workspace): ToolOutcome {
  const config = ws.configJson();
  const activeSeason = ws.activeSeasonId();
  const seasonIds = ws.listSeasonIds();
  const seasons = seasonIds.map((id) => {
    const season = ws.seasonJson(id);
    const missions = Array.isArray(season.missions) ? season.missions.length : 0;
    let rewards = 0;
    if (isRecord(season.rewards)) {
      for (const track of Object.values(season.rewards)) {
        if (!isRecord(track)) continue;
        for (const list of Object.values(track)) {
          if (Array.isArray(list)) rewards += list.length;
        }
      }
    }
    return { id, name: season.name ?? id, missions, rewards, active: id === activeSeason };
  });
  return {
    ok: true,
    dataDir: ws.dataDir,
    activeSeason,
    seasons,
    storage: isRecord(config.storage) ? config.storage.type ?? 'yaml' : 'yaml',
    leveling: config.leveling ?? {},
    actions: isRecord(config.xp) && isRecord(config.xp.actions) ? config.xp.actions : {},
  };
}

export function listMissions(
  ws: Workspace,
  args: { seasonId?: string; reset?: string; type?: string },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const season = ws.seasonJson(seasonId);
  const missions = Array.isArray(season.missions) ? season.missions : [];
  const filtered = missions.filter((mission) => {
    if (!isRecord(mission)) return false;
    if (args.reset && String(mission.reset).toUpperCase() !== args.reset.toUpperCase()) return false;
    if (args.type && String(mission.type).toUpperCase() !== args.type.toUpperCase()) return false;
    return true;
  });
  return { ok: true, seasonId, count: filtered.length, missions: filtered };
}

export function listRewards(
  ws: Workspace,
  args: { seasonId?: string; track?: string; level?: number },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const season = ws.seasonJson(seasonId);
  const rewards = isRecord(season.rewards) ? season.rewards : {};
  const track = args.track ? trackOf(args.track) : undefined;
  const out: Record<string, unknown> = {};
  for (const key of Object.keys(rewards)) {
    if (track && key !== track) continue;
    const levels = rewards[key];
    if (!isRecord(levels)) continue;
    const filtered: Record<string, unknown> = {};
    for (const [levelKey, list] of Object.entries(levels)) {
      if (args.level !== undefined && Number(levelKey) !== args.level) continue;
      filtered[levelKey] = list;
    }
    out[key] = filtered;
  }
  return { ok: true, seasonId, rewards: out };
}

export function readConfigFile(ws: Workspace, args: { file: string }): ToolOutcome {
  const file = args.file === 'config' || args.file === 'config.yml' ? 'config' : args.file;
  const path = file === 'config' ? ws.configPath : ws.seasonPath(file);
  return { ok: true, file: path, content: ws.readDocument(path).toString() };
}

// ----------------------------------------------------------------- writes

export function upsertMission(
  ws: Workspace,
  args: { seasonId?: string; mission: Record<string, unknown> },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const mission = normalizeMission(args.mission);
  const missionIssues = validateMission(mission);
  if (hasErrors(missionIssues)) {
    return fail('mission rejected, nothing was written', missionIssues);
  }
  const doc = ws.readSeason(seasonId);
  const index = missionIndex(doc, mission.id);
  if (index >= 0) {
    doc.setIn(['missions', index], mission);
  } else {
    ensureSeq(doc, ['missions']).add(mission);
  }
  const seasonIssues = validateSeason(doc.toJS());
  if (hasErrors(seasonIssues)) {
    return fail('the resulting season would be invalid, nothing was written', seasonIssues);
  }
  ws.writeSeason(seasonId, doc);
  return {
    ok: true,
    seasonId,
    action: index >= 0 ? 'updated' : 'created',
    mission,
    issues: seasonIssues,
    note: 'Run /bp admin reload on the server to apply this.',
  };
}

export function deleteMission(
  ws: Workspace,
  args: { seasonId?: string; missionId: string },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const doc = ws.readSeason(seasonId);
  const index = missionIndex(doc, args.missionId);
  if (index < 0) {
    return fail(`no mission '${args.missionId}' in season '${seasonId}'`);
  }
  doc.deleteIn(['missions', index]);
  const seasonIssues = validateSeason(doc.toJS());
  if (hasErrors(seasonIssues)) {
    return fail('the resulting season would be invalid, nothing was written', seasonIssues);
  }
  ws.writeSeason(seasonId, doc);
  return { ok: true, seasonId, deleted: args.missionId, note: 'Run /bp admin reload to apply this.' };
}

export function setLevelRewards(
  ws: Workspace,
  args: { seasonId?: string; track: string; level: number; rewards: Record<string, unknown>[] },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const track = trackOf(args.track);
  if (!Number.isInteger(args.level) || args.level < 1) {
    return fail('level must be a whole number of at least 1');
  }
  const rewards = args.rewards.map(normalizeReward);
  const issues = rewards.flatMap((reward, index) => validateReward(reward, `rewards[${index}]`));
  if (hasErrors(issues)) {
    return fail('reward rejected, nothing was written', issues);
  }
  const doc = ws.readSeason(seasonId);
  doc.setIn(['rewards', track, String(args.level)], rewards);
  const seasonIssues = validateSeason(doc.toJS());
  if (hasErrors(seasonIssues)) {
    return fail('the resulting season would be invalid, nothing was written', seasonIssues);
  }
  ws.writeSeason(seasonId, doc);
  return {
    ok: true,
    seasonId,
    track,
    level: args.level,
    rewards,
    issues: seasonIssues,
    note: 'Run /bp admin reload to apply this.',
  };
}

export function addReward(
  ws: Workspace,
  args: { seasonId?: string; track: string; level: number; reward: Record<string, unknown> },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const track = trackOf(args.track);
  const reward = normalizeReward(args.reward);
  const issues = validateReward(reward);
  if (hasErrors(issues)) {
    return fail('reward rejected, nothing was written', issues);
  }
  const doc = ws.readSeason(seasonId);
  const path = ['rewards', track, String(args.level)];
  const seq = ensureSeq(doc, path);
  seq.add(reward);
  const seasonIssues = validateSeason(doc.toJS());
  if (hasErrors(seasonIssues)) {
    return fail('the resulting season would be invalid, nothing was written', seasonIssues);
  }
  ws.writeSeason(seasonId, doc);
  return {
    ok: true,
    seasonId,
    track,
    level: args.level,
    count: seq.items.length,
    note: 'Run /bp admin reload to apply this.',
  };
}

export function deleteReward(
  ws: Workspace,
  args: { seasonId?: string; track: string; level: number; index: number },
): ToolOutcome {
  const seasonId = requireSeasonId(ws, args.seasonId);
  const track = trackOf(args.track);
  const doc = ws.readSeason(seasonId);
  const path = ['rewards', track, String(args.level)];
  const seq = doc.getIn(path);
  if (!isSeq(seq)) {
    return fail(`no rewards at ${track} level ${args.level}`);
  }
  if (args.index < 0 || args.index >= seq.items.length) {
    return fail(`index out of range: ${track} level ${args.level} has ${seq.items.length} rewards`);
  }
  doc.deleteIn([...path, args.index]);
  const seasonIssues = validateSeason(doc.toJS());
  if (hasErrors(seasonIssues)) {
    return fail('the resulting season would be invalid, nothing was written', seasonIssues);
  }
  ws.writeSeason(seasonId, doc);
  return { ok: true, seasonId, track, level: args.level, removedIndex: args.index, note: 'Run /bp admin reload to apply this.' };
}

export function setActionXp(
  ws: Workspace,
  args: {
    action: string;
    xp?: number;
    xpPerMinute?: number;
    enabled?: boolean;
    cooldownSeconds?: number;
    targets?: string[];
    hostileOnly?: boolean;
  },
): ToolOutcome {
  if (!ACTION_KEYS.includes(args.action as never)) {
    return fail(`unknown action '${args.action}', use one of ${ACTION_KEYS.join(', ')}`);
  }
  const doc = ws.readConfig();
  const base = ['xp', 'actions', args.action];
  if (args.xp !== undefined) doc.setIn([...base, 'xp'], args.xp);
  if (args.xpPerMinute !== undefined) doc.setIn([...base, 'xp-per-minute'], args.xpPerMinute);
  if (args.enabled !== undefined) doc.setIn([...base, 'enabled'], args.enabled);
  if (args.cooldownSeconds !== undefined) doc.setIn([...base, 'cooldown-seconds'], args.cooldownSeconds);
  if (args.hostileOnly !== undefined) doc.setIn([...base, 'hostile-only'], args.hostileOnly);
  if (args.targets !== undefined) {
    doc.setIn([...base, 'targets'], args.targets.map((target) => target.toUpperCase()));
  }
  const issues = validateConfig(doc.toJS());
  if (hasErrors(issues)) {
    return fail('the resulting config would be invalid, nothing was written', issues);
  }
  ws.writeConfig(doc);
  const action = (doc.toJS() as Record<string, any>).xp?.actions?.[args.action] ?? {};
  return { ok: true, action: args.action, settings: action, issues, note: 'Run /bp admin reload to apply this.' };
}

export function setLeveling(
  ws: Workspace,
  args: {
    seasonId?: string;
    formula?: 'exponential' | 'linear';
    baseXp?: number;
    growth?: number;
    linearIncrement?: number;
    maxLevel?: number;
  },
): ToolOutcome {
  const target = args.seasonId ? ws.readSeason(args.seasonId) : ws.readConfig();
  const path = ['leveling'];
  if (args.formula !== undefined) target.setIn([...path, 'formula'], args.formula);
  if (args.baseXp !== undefined) target.setIn([...path, 'base-xp'], args.baseXp);
  if (args.growth !== undefined) target.setIn([...path, 'growth'], args.growth);
  if (args.linearIncrement !== undefined) target.setIn([...path, 'linear-increment'], args.linearIncrement);
  if (args.maxLevel !== undefined) target.setIn([...path, 'max-level'], args.maxLevel);

  if (args.seasonId) {
    const issues = validateSeason(target.toJS());
    if (hasErrors(issues)) {
      return fail('the resulting season would be invalid, nothing was written', issues);
    }
    ws.writeSeason(args.seasonId, target);
  } else {
    const issues = validateConfig(target.toJS());
    if (hasErrors(issues)) {
      return fail('the resulting config would be invalid, nothing was written', issues);
    }
    ws.writeConfig(target);
  }
  return {
    ok: true,
    scope: args.seasonId ?? 'config',
    leveling: (target.toJS() as Record<string, any>).leveling,
    note: 'Run /bp admin reload to apply this.',
  };
}

export function createSeason(
  ws: Workspace,
  args: {
    id: string;
    name?: string;
    description?: string;
    starts?: string;
    ends?: string;
    activate?: boolean;
  },
): ToolOutcome {
  const id = args.id.trim().toLowerCase();
  if (!/^[a-z0-9][a-z0-9_-]{0,63}$/.test(id)) {
    return fail('season id must match [a-z0-9][a-z0-9_-]{0,63}');
  }
  if (ws.listSeasonIds().includes(id)) {
    return fail(`season '${id}' already exists`);
  }
  const now = new Date();
  const starts = args.starts ?? now.toISOString().replace(/\.\d{3}Z$/, 'Z');
  const ends =
    args.ends ?? new Date(now.getTime() + 60 * 24 * 3600 * 1000).toISOString().replace(/\.\d{3}Z$/, 'Z');

  const season = {
    id,
    name: args.name?.trim() || id,
    description: args.description ?? 'Created by the BattlePass MCP server.',
    starts,
    ends,
    missions: [
      {
        id: 'daily_mine_64',
        name: '&eStonebreaker',
        description: 'Mine 64 stone blocks',
        type: 'BLOCK_BREAK',
        reset: 'DAILY',
        amount: 64,
        xp: 250,
        targets: ['STONE', 'COBBLESTONE', 'DEEPSLATE'],
      },
      {
        id: 'daily_hunt_15',
        name: '&cMonster Hunter',
        description: 'Kill 15 hostile mobs',
        type: 'MOB_KILL',
        reset: 'DAILY',
        amount: 15,
        xp: 200,
      },
      {
        id: 'weekly_playtime_120',
        name: '&bDedicated',
        description: 'Play for 2 hours',
        type: 'PLAY_TIME',
        reset: 'WEEKLY',
        amount: 120,
        xp: 900,
      },
    ],
    rewards: {
      free: {
        '2': [
          { type: 'ITEM', material: 'DIAMOND', amount: 3 },
          { type: 'COMMAND', command: 'give {player} golden_apple 1', as: 'CONSOLE' },
        ],
        '5': [{ type: 'ITEM', material: 'NETHERITE_INGOT', amount: 1 }],
      },
      premium: {
        '2': [{ type: 'MONEY', amount: 500 }],
        '5': [
          { type: 'PERMISSION', permission: 'battlepass.cosmetic.season', 'duration-days': 30 },
          { type: 'ITEM', material: 'ELYTRA', amount: 1 },
        ],
      },
    },
  };

  const issues = validateSeason(season);
  if (hasErrors(issues)) {
    return fail('generated season failed validation, nothing was written', issues);
  }
  const doc = new Document(season);
  ws.writeSeason(id, doc);

  let activated = false;
  if (args.activate) {
    const config = ws.readConfig();
    config.setIn(['season', 'active'], id);
    const configIssues = validateConfig(config.toJS());
    if (hasErrors(configIssues)) {
      return { ok: false, message: 'season created but activation failed', issues: configIssues };
    }
    ws.writeConfig(config);
    activated = true;
  }
  return {
    ok: true,
    seasonId: id,
    file: ws.seasonPath(id),
    activated,
    season,
    note: 'Run /bp admin reload to apply this.',
  };
}

export function activateSeason(ws: Workspace, args: { id: string }): ToolOutcome {
  if (!ws.listSeasonIds().includes(args.id)) {
    return fail(`season '${args.id}' does not exist; known seasons: ${ws.listSeasonIds().join(', ') || 'none'}`);
  }
  const config = ws.readConfig();
  config.setIn(['season', 'active'], args.id);
  const issues = validateConfig(config.toJS());
  if (hasErrors(issues)) {
    return fail('the resulting config would be invalid, nothing was written', issues);
  }
  ws.writeConfig(config);
  return { ok: true, activeSeason: args.id, note: 'Run /bp admin reload to apply this.' };
}

export function validateAll(ws: Workspace): ToolOutcome {
  const results: { file: string; issues: Issue[] }[] = [];
  results.push({ file: 'config.yml', issues: validateConfig(ws.configJson()) });
  for (const id of ws.listSeasonIds()) {
    results.push({ file: `${id}.yml`, issues: validateSeason(ws.seasonJson(id)) });
  }
  const errors = results.flatMap((result) =>
    result.issues.filter((issue) => issue.severity === 'error').map((issue) => ({ file: result.file, ...issue })),
  );
  const warnings = results.flatMap((result) =>
    result.issues.filter((issue) => issue.severity === 'warning').map((issue) => ({ file: result.file, ...issue })),
  );
  return { ok: errors.length === 0, errors, warnings, files: results.map((r) => r.file) };
}
