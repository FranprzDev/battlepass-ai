/** Shared shapes. These mirror dev.franprz.battlepass.config.SeasonParser in the plugin. */

export type Severity = 'error' | 'warning';

export interface Issue {
  severity: Severity;
  path: string;
  message: string;
}

export const MISSION_TYPES = [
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
] as const;

export type MissionType = (typeof MISSION_TYPES)[number];

export const RESET_PERIODS = ['DAILY', 'WEEKLY', 'SEASONAL'] as const;
export type ResetPeriod = (typeof RESET_PERIODS)[number];

export const REWARD_TYPES = ['ITEM', 'COMMAND', 'PERMISSION', 'MONEY'] as const;
export type RewardType = (typeof REWARD_TYPES)[number];

export const TRACKS = ['free', 'premium'] as const;
export type Track = (typeof TRACKS)[number];

export const ACTION_KEYS = [
  'block-break',
  'block-place',
  'mob-kill',
  'fish-catch',
  'craft',
  'smelt',
  'playtime',
] as const;

export type ActionKey = (typeof ACTION_KEYS)[number];

/** Mission types that ignore `targets`; the plugin warns when one sets them. */
export const UNTARGETABLE: ReadonlySet<MissionType> = new Set<MissionType>([
  'FISH_CATCH',
  'PLAY_TIME',
  'ENCHANT',
]);

export interface Mission {
  id: string;
  name: string;
  description?: string;
  type: MissionType;
  reset: ResetPeriod;
  amount: number;
  xp: number;
  targets?: string[];
  icon?: string;
}

export interface Reward {
  type: RewardType;
  material?: string;
  amount?: number;
  command?: string;
  as?: 'CONSOLE' | 'PLAYER';
  permission?: string;
  'duration-days'?: number;
  name?: string;
}

export const ID_PATTERN = /^[a-z0-9][a-z0-9_-]{0,63}$/;

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}
