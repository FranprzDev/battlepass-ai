#!/usr/bin/env node
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import { z } from 'zod';
import { Workspace } from './workspace.js';
import {
  ToolOutcome,
  activateSeason,
  addReward,
  createSeason,
  deleteMission,
  deleteReward,
  getConfigSummary,
  listMissions,
  listRewards,
  readConfigFile,
  setActionXp,
  setLevelRewards,
  setLeveling,
  upsertMission,
  validateAll,
} from './tools.js';

/**
 * MCP server for the BattlePass Paper plugin.
 *
 * It reads and writes the plugin's own YAML files, so whatever it changes is exactly what the
 * plugin loads on `/bp admin reload`.
 */

function dataDirFromArgv(): string | undefined {
  const index = process.argv.indexOf('--data-dir');
  if (index >= 0 && process.argv[index + 1]) {
    return process.argv[index + 1];
  }
  const inline = process.argv.find((arg) => arg.startsWith('--data-dir='));
  return inline ? inline.slice('--data-dir='.length) : undefined;
}

let cached: Workspace | undefined;
function workspace(): Workspace {
  if (!cached) {
    cached = Workspace.resolve(dataDirFromArgv());
  }
  return cached;
}

function respond(result: ToolOutcome) {
  return {
    content: [{ type: 'text' as const, text: JSON.stringify(result, null, 2) }],
    isError: result.ok === false,
  };
}

function guard(run: () => ToolOutcome) {
  try {
    return respond(run());
  } catch (error) {
    return respond({ ok: false, message: error instanceof Error ? error.message : String(error) });
  }
}

const server = new McpServer({
  name: 'battlepass-ai',
  version: '0.1.0',
});

const seasonArg = z
  .string()
  .optional()
  .describe('Season id. Defaults to the active season in config.yml.');

server.tool(
  'get_config_summary',
  'Read the battle pass configuration: active season, every season with mission and reward counts, leveling curve and XP per action.',
  {},
  async () => guard(() => getConfigSummary(workspace())),
);

server.tool(
  'list_missions',
  'List the missions of a season, optionally filtered by reset period (DAILY, WEEKLY, SEASONAL) or mission type.',
  {
    seasonId: seasonArg,
    reset: z.enum(['DAILY', 'WEEKLY', 'SEASONAL']).optional(),
    type: z.string().optional().describe('Mission type, for example BLOCK_BREAK or MOB_KILL.'),
  },
  async (args) => guard(() => listMissions(workspace(), args)),
);

server.tool(
  'upsert_mission',
  'Create a mission or update the mission with the same id. The file is validated before it is written; nothing is written if the result would be invalid.',
  {
    seasonId: seasonArg,
    mission: z
      .object({
        id: z.string().describe('lowercase id, [a-z0-9_-], unique inside the season'),
        name: z.string().optional().describe('display name, & colour codes allowed'),
        description: z.string().optional(),
        type: z
          .enum([
            'BLOCK_BREAK',
            'BLOCK_PLACE',
            'MOB_KILL',
            'FISH_CATCH',
            'CRAFT',
            'SMELT',
            'PLAY_TIME',
            'ENCHANT',
            'TAME',
            'BREED',
          ])
          .describe('what the mission counts'),
        reset: z.enum(['DAILY', 'WEEKLY', 'SEASONAL']),
        amount: z.number().int().positive().describe('how many times the action must happen'),
        xp: z.number().int().min(0).describe('XP granted when the mission completes'),
        targets: z
          .array(z.string())
          .optional()
          .describe('material or entity names; empty means any'),
        icon: z.string().optional().describe('material used as the GUI icon'),
      })
      .describe('the mission to create or update'),
  },
  async (args) => guard(() => upsertMission(workspace(), args)),
);

server.tool(
  'delete_mission',
  'Remove a mission from a season by id.',
  { seasonId: seasonArg, missionId: z.string() },
  async (args) => guard(() => deleteMission(workspace(), args)),
);

server.tool(
  'list_rewards',
  'List the rewards of a season, optionally for one track (free or premium) or one level.',
  {
    seasonId: seasonArg,
    track: z.enum(['free', 'premium']).optional(),
    level: z.number().int().min(1).optional(),
  },
  async (args) => guard(() => listRewards(workspace(), args)),
);

server.tool(
  'set_level_rewards',
  'Replace every reward at one level of one track. Validated before writing.',
  {
    seasonId: seasonArg,
    track: z.enum(['free', 'premium']),
    level: z.number().int().min(1),
    rewards: z.array(
      z.object({
        type: z.enum(['ITEM', 'COMMAND', 'PERMISSION', 'MONEY']),
        material: z.string().optional(),
        amount: z.number().optional(),
        command: z.string().optional().describe('use {player} for the player name'),
        as: z.enum(['CONSOLE', 'PLAYER']).optional(),
        permission: z.string().optional(),
        'duration-days': z.number().optional().describe('0 or omitted means permanent'),
        name: z.string().optional(),
      }),
    ),
  },
  async (args) => guard(() => setLevelRewards(workspace(), args)),
);

server.tool(
  'add_reward',
  'Append one reward to a level without touching the others.',
  {
    seasonId: seasonArg,
    track: z.enum(['free', 'premium']),
    level: z.number().int().min(1),
    reward: z.object({
      type: z.enum(['ITEM', 'COMMAND', 'PERMISSION', 'MONEY']),
      material: z.string().optional(),
      amount: z.number().optional(),
      command: z.string().optional(),
      as: z.enum(['CONSOLE', 'PLAYER']).optional(),
      permission: z.string().optional(),
      'duration-days': z.number().optional(),
      name: z.string().optional(),
    }),
  },
  async (args) => guard(() => addReward(workspace(), args)),
);

server.tool(
  'delete_reward',
  'Remove one reward from a level by its index in the list.',
  {
    seasonId: seasonArg,
    track: z.enum(['free', 'premium']),
    level: z.number().int().min(1),
    index: z.number().int().min(0),
  },
  async (args) => guard(() => deleteReward(workspace(), args)),
);

server.tool(
  'set_action_xp',
  'Change how much XP an action gives: block-break, block-place, mob-kill, fish-catch, craft, smelt or playtime (xpPerMinute).',
  {
    action: z.enum(['block-break', 'block-place', 'mob-kill', 'fish-catch', 'craft', 'smelt', 'playtime']),
    xp: z.number().min(0).optional(),
    xpPerMinute: z.number().min(0).optional().describe('playtime only'),
    enabled: z.boolean().optional(),
    cooldownSeconds: z.number().int().min(0).optional(),
    targets: z.array(z.string()).optional(),
    hostileOnly: z.boolean().optional().describe('mob-kill only'),
  },
  async (args) => guard(() => setActionXp(workspace(), args)),
);

server.tool(
  'set_leveling',
  'Change the level curve, globally (config.yml) or for one season. exponential: baseXp * growth^(level-1); linear: baseXp + linearIncrement*(level-1).',
  {
    seasonId: z.string().optional().describe('omit to change config.yml'),
    formula: z.enum(['exponential', 'linear']).optional(),
    baseXp: z.number().positive().optional(),
    growth: z.number().min(1).optional(),
    linearIncrement: z.number().min(0).optional(),
    maxLevel: z.number().int().min(2).optional(),
  },
  async (args) => guard(() => setLeveling(workspace(), args)),
);

server.tool(
  'create_season',
  'Create a new season file with starter missions and rewards. Optionally make it the active season.',
  {
    id: z.string().describe('lowercase id, [a-z0-9_-]'),
    name: z.string().optional(),
    description: z.string().optional(),
    starts: z.string().optional().describe('ISO-8601, defaults to now'),
    ends: z.string().optional().describe('ISO-8601, defaults to 60 days from now'),
    activate: z.boolean().optional(),
  },
  async (args) => guard(() => createSeason(workspace(), args)),
);

server.tool(
  'activate_season',
  'Make an existing season the active one by writing season.active in config.yml.',
  { id: z.string() },
  async (args) => guard(() => activateSeason(workspace(), args)),
);

server.tool(
  'validate_config',
  'Check config.yml and every season file against the rules the plugin enforces, without writing anything.',
  {},
  async () => guard(() => validateAll(workspace())),
);

server.tool(
  'read_config_file',
  'Return the raw text of config.yml or one season file.',
  { file: z.string().describe("'config' or a season id") },
  async (args) => guard(() => readConfigFile(workspace(), args)),
);

async function main() {
  const transport = new StdioServerTransport();
  await server.connect(transport);
  console.error(`battlepass-ai MCP server ready (data dir: ${workspace().dataDir})`);
}

main().catch((error) => {
  console.error('battlepass-ai MCP server failed to start:', error);
  process.exit(1);
});
