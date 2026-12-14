import { fileURLToPath } from 'node:url';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js';

/**
 * Drives the MCP server over stdio against a real plugin data folder.
 *
 *   node scripts/live-check.mjs /path/to/server/plugins/BattlePass
 *
 * Handy as a manual end-to-end check: it creates a season, adds a mission, changes rewards,
 * XP and the level curve, then validates everything. Nothing is applied to the running server
 * until `/bp admin reload` runs.
 */
const dataDir = process.argv[2];
if (!dataDir) {
  console.error('usage: node scripts/live-check.mjs <plugin-data-dir>');
  process.exit(1);
}

const transport = new StdioClientTransport({
  command: process.execPath,
  args: [fileURLToPath(new URL('../dist/index.js', import.meta.url)), '--data-dir', dataDir],
  stderr: 'pipe',
});
const client = new Client({ name: 'live-check', version: '0.1.0' });
await client.connect(transport);

const call = async (name, args = {}) => {
  const res = await client.callTool({ name, arguments: args });
  const body = JSON.parse(res.content[0].text);
  console.log(`--- ${name} -> ok=${body.ok}`);
  return body;
};

const summary = await call('get_config_summary');
console.log(JSON.stringify(summary.seasons, null, 1));

const created = await call('create_season', {
  id: 'ai-season',
  name: '&bAI Season',
  description: 'Written by the MCP server',
  activate: true,
});
console.log('created:', created.seasonId, 'activated:', created.activated);

await call('upsert_mission', {
  mission: {
    id: 'daily_tame_wolf',
    name: '&bWolf Whisperer',
    description: 'Tame 2 wolves',
    type: 'TAME',
    reset: 'DAILY',
    amount: 2,
    xp: 300,
    targets: ['WOLF'],
  },
});

await call('set_level_rewards', {
  track: 'free',
  level: 3,
  rewards: [
    { type: 'ITEM', material: 'DIAMOND', amount: 5 },
    { type: 'COMMAND', command: 'give {player} golden_apple 2', as: 'CONSOLE' },
  ],
});

await call('set_action_xp', { action: 'mob-kill', xp: 9 });
await call('set_leveling', { formula: 'linear', baseXp: 800, linearIncrement: 400, maxLevel: 40 });

const validation = await call('validate_config');
console.log('errors:', JSON.stringify(validation.errors), 'warnings:', JSON.stringify(validation.warnings));
await client.close();
