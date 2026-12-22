import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { parse } from 'yaml';

import { Workspace } from '../dist/workspace.js';
import {
  activateSeason,
  addReward,
  createSeason,
  deleteMission,
  deleteReward,
  getConfigSummary,
  listMissions,
  listRewards,
  setActionXp,
  setLevelRewards,
  setLeveling,
  upsertMission,
  validateAll,
} from '../dist/tools.js';
import { hasErrors, validateConfig, validateSeason } from '../dist/validate.js';

const repoRoot = path.resolve(import.meta.dirname, '..', '..');
const pluginResources = path.join(repoRoot, 'plugin', 'src', 'main', 'resources');
const examples = path.join(repoRoot, 'schema', 'examples');

function readYaml(file) {
  return parse(fs.readFileSync(file, 'utf8'));
}

/** A throwaway copy of the plugin's data folder. */
function makeWorkspace() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'battlepass-'));
  fs.mkdirSync(path.join(dir, 'seasons'), { recursive: true });
  fs.copyFileSync(path.join(pluginResources, 'config.yml'), path.join(dir, 'config.yml'));
  fs.copyFileSync(
    path.join(pluginResources, 'seasons', 'season-1.yml'),
    path.join(dir, 'seasons', 'season-1.yml'),
  );
  return new Workspace(dir);
}

test('shared fixtures validate the same way as the plugin', () => {
  assert.equal(hasErrors(validateSeason(readYaml(path.join(examples, 'season-minimal.yml')))), false);
  assert.equal(hasErrors(validateSeason(readYaml(path.join(examples, 'season-ai-generated.yml')))), false);
  assert.equal(hasErrors(validateSeason(readYaml(path.join(examples, 'season-invalid.yml')))), true);
  assert.equal(hasErrors(validateConfig(readYaml(path.join(examples, 'config-invalid.yml')))), true);
});

test('summary reports the active season from config.yml', () => {
  const ws = makeWorkspace();
  const summary = getConfigSummary(ws);
  assert.equal(summary.ok, true);
  assert.equal(summary.activeSeason, 'season-1');
  const season = summary.seasons.find((entry) => entry.id === 'season-1');
  assert.equal(season.missions, 8);
  assert.ok(season.rewards > 20);
});

test('upsert_mission writes a new mission that the reader sees back', () => {
  const ws = makeWorkspace();
  const result = upsertMission(ws, {
    mission: {
      id: 'daily_shear_5',
      name: '&fShepherd',
      type: 'TAME',
      reset: 'DAILY',
      amount: 5,
      xp: 150,
      targets: ['sheep'],
    },
  });
  assert.equal(result.ok, true);
  assert.equal(result.action, 'created');

  const missions = listMissions(ws, { type: 'TAME' });
  assert.equal(missions.count, 1);
  assert.equal(missions.missions[0].id, 'daily_shear_5');
  assert.deepEqual(missions.missions[0].targets, ['SHEEP']);
  assert.equal(hasErrors(validateSeason(ws.seasonJson('season-1'))), false);
});

test('upsert_mission updates in place and keeps one copy', () => {
  const ws = makeWorkspace();
  upsertMission(ws, {
    mission: { id: 'daily_mine_64', type: 'BLOCK_BREAK', reset: 'DAILY', amount: 128, xp: 400 },
  });
  const missions = listMissions(ws, {});
  const matching = missions.missions.filter((mission) => mission.id === 'daily_mine_64');
  assert.equal(matching.length, 1);
  assert.equal(matching[0].amount, 128);
  assert.equal(matching[0].xp, 400);
});

test('invalid input is rejected and the file is left untouched', () => {
  const ws = makeWorkspace();
  const before = fs.readFileSync(path.join(ws.dataDir, 'seasons', 'season-1.yml'), 'utf8');
  const result = upsertMission(ws, {
    mission: { id: 'Broken Id', type: 'NOT_A_TYPE', reset: 'DAILY', amount: 0, xp: -1 },
  });
  assert.equal(result.ok, false);
  assert.ok(result.issues.length >= 3);
  const after = fs.readFileSync(path.join(ws.dataDir, 'seasons', 'season-1.yml'), 'utf8');
  assert.equal(before, after);
});

test('set_action_xp changes XP and keeps the rest of the file, comments included', () => {
  const ws = makeWorkspace();
  const configPath = path.join(ws.dataDir, 'config.yml');
  fs.appendFileSync(configPath, '\n# a comment that must survive\n');
  const result = setActionXp(ws, { action: 'block-break', xp: 7 });
  assert.equal(result.ok, true);
  const config = readYaml(configPath);
  assert.equal(config.xp.actions['block-break'].xp, 7);
  assert.equal(config.xp.actions['mob-kill'].xp, 5);
  assert.match(fs.readFileSync(configPath, 'utf8'), /# a comment that must survive/);
});

test('set_leveling and set_level_rewards round-trip', () => {
  const ws = makeWorkspace();
  assert.equal(setLeveling(ws, { formula: 'linear', baseXp: 500, linearIncrement: 250, maxLevel: 30 }).ok, true);
  assert.equal(readYaml(path.join(ws.dataDir, 'config.yml')).leveling.formula, 'linear');

  assert.equal(
    setLevelRewards(ws, {
      track: 'premium',
      level: 12,
      rewards: [
        { type: 'MONEY', amount: 750 },
        { type: 'COMMAND', command: 'give {player} diamond 5' },
      ],
    }).ok,
    true,
  );
  const rewards = listRewards(ws, { track: 'premium', level: 12 });
  assert.equal(rewards.rewards.premium['12'].length, 2);
  assert.equal(hasErrors(validateSeason(ws.seasonJson('season-1'))), false);
});

test('add_reward creates the rewards list for a level that has none', () => {
  const ws = makeWorkspace();
  const result = addReward(ws, { track: 'free', level: 50, reward: { type: 'ITEM', material: 'apple', amount: 3 } });
  assert.equal(result.ok, true, JSON.stringify(result));
  const season = ws.seasonJson('season-1');
  assert.deepEqual(season.rewards.free['50'], [{ type: 'ITEM', material: 'APPLE', amount: 3 }]);
  assert.equal(hasErrors(validateSeason(season)), false);

  const second = addReward(ws, { track: 'premium', level: 47, reward: { type: 'MONEY', amount: 250 } });
  assert.equal(second.ok, true, JSON.stringify(second));
  const after = ws.seasonJson('season-1');
  assert.deepEqual(after.rewards.premium['47'], [{ type: 'MONEY', amount: 250 }]);
  assert.equal(hasErrors(validateSeason(after)), false);
});

test('add_reward appends, delete_reward removes by index', () => {
  const ws = makeWorkspace();
  assert.equal(addReward(ws, { track: 'free', level: 1, reward: { type: 'ITEM', material: 'apple', amount: 2 } }).ok, true);
  let rewards = listRewards(ws, { track: 'free', level: 1 }).rewards.free['1'];
  assert.equal(rewards.length, 2);
  assert.equal(rewards[1].material, 'APPLE');

  assert.equal(deleteReward(ws, { track: 'free', level: 1, index: 1 }).ok, true);
  rewards = listRewards(ws, { track: 'free', level: 1 }).rewards.free['1'];
  assert.equal(rewards.length, 1);
});

test('delete_mission removes only the requested mission', () => {
  const ws = makeWorkspace();
  assert.equal(deleteMission(ws, { missionId: 'daily_fish_5' }).ok, true);
  assert.equal(listMissions(ws, {}).count, 7);
  assert.equal(deleteMission(ws, { missionId: 'daily_fish_5' }).ok, false);
});

test('create_season writes a valid season and can activate it', () => {
  const ws = makeWorkspace();
  const created = createSeason(ws, { id: 'season-2', name: 'Season 2', activate: true });
  assert.equal(created.ok, true);
  assert.equal(created.activated, true);
  assert.ok(fs.existsSync(path.join(ws.dataDir, 'seasons', 'season-2.yml')));
  assert.equal(ws.activeSeasonId(), 'season-2');
  assert.equal(hasErrors(validateSeason(ws.seasonJson('season-2'))), false);

  const duplicate = createSeason(ws, { id: 'season-2' });
  assert.equal(duplicate.ok, false);

  assert.equal(activateSeason(ws, { id: 'season-1' }).ok, true);
  assert.equal(ws.activeSeasonId(), 'season-1');
  assert.equal(activateSeason(ws, { id: 'nope' }).ok, false);
});

test('validate_config passes on the shipped files', () => {
  const ws = makeWorkspace();
  const result = validateAll(ws);
  assert.equal(result.ok, true);
  assert.deepEqual(result.errors, []);
});

test('a bad season file is reported by validate_config', () => {
  const ws = makeWorkspace();
  fs.copyFileSync(path.join(examples, 'season-invalid.yml'), path.join(ws.dataDir, 'seasons', 'season-invalid.yml'));
  const result = validateAll(ws);
  assert.equal(result.ok, false);
  assert.ok(result.errors.some((issue) => issue.file === 'season-invalid.yml'));
});
