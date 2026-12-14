import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js';

const repoRoot = path.resolve(import.meta.dirname, '..', '..');
const pluginResources = path.join(repoRoot, 'plugin', 'src', 'main', 'resources');

function makeDataDir() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'battlepass-proto-'));
  fs.mkdirSync(path.join(dir, 'seasons'), { recursive: true });
  fs.copyFileSync(path.join(pluginResources, 'config.yml'), path.join(dir, 'config.yml'));
  fs.copyFileSync(
    path.join(pluginResources, 'seasons', 'season-1.yml'),
    path.join(dir, 'seasons', 'season-1.yml'),
  );
  return dir;
}

test('the server speaks MCP over stdio and every tool answers', async () => {
  const dataDir = makeDataDir();
  const transport = new StdioClientTransport({
    command: process.execPath,
    args: [path.join(import.meta.dirname, '..', 'dist', 'index.js'), '--data-dir', dataDir],
    stderr: 'pipe',
  });
  const client = new Client({ name: 'battlepass-test', version: '0.1.0' });
  await client.connect(transport);

  try {
    const listed = await client.listTools();
    const names = listed.tools.map((tool) => tool.name).sort();
    assert.deepEqual(names, [
      'activate_season',
      'add_reward',
      'create_season',
      'delete_mission',
      'delete_reward',
      'get_config_summary',
      'list_missions',
      'list_rewards',
      'read_config_file',
      'set_action_xp',
      'set_level_rewards',
      'set_leveling',
      'upsert_mission',
      'validate_config',
    ]);

    const summary = await client.callTool({ name: 'get_config_summary', arguments: {} });
    const summaryBody = JSON.parse(summary.content[0].text);
    assert.equal(summaryBody.activeSeason, 'season-1');

    const created = await client.callTool({
      name: 'upsert_mission',
      arguments: {
        mission: {
          id: 'weekly_boss_3',
          name: '&4Boss Slayer',
          type: 'MOB_KILL',
          reset: 'WEEKLY',
          amount: 3,
          xp: 500,
          targets: ['ENDER_DRAGON', 'WITHER'],
        },
      },
    });
    assert.equal(JSON.parse(created.content[0].text).ok, true);

    const invalid = await client.callTool({
      name: 'upsert_mission',
      arguments: { mission: { id: 'BAD ID', type: 'MOB_KILL', reset: 'DAILY', amount: 1, xp: 1 } },
    });
    assert.equal(JSON.parse(invalid.content[0].text).ok, false);

    const validated = await client.callTool({ name: 'validate_config', arguments: {} });
    assert.equal(JSON.parse(validated.content[0].text).ok, true);
  } finally {
    await client.close();
  }
});
