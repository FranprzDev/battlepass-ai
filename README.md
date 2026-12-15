# BattlePass AI

A battle pass for Paper 1.21 servers, plus an MCP server so an AI can configure it.

Levels, XP from gameplay, daily/weekly/seasonal missions, free and premium reward tracks, a GUI to
claim rewards, and YAML you can edit by hand or through your assistant.

**The point of the project:** *configure your battle pass by talking to your AI.* Instead of editing
YAML and reloading, you say "make mob kills worth 9 XP, add a weekly mission for taming two wolves,
and put 5 diamonds at free level 3" and the assistant calls the MCP server, which writes the exact
files the plugin reads.

```
You  ->  AI assistant  ->  MCP server (mcp/)  ->  plugins/BattlePass/*.yml  ->  /bp admin reload
```

The MCP server validates every change with the same rules the plugin enforces, and refuses to write
a file that would not load.

## What works

| Area | Status |
| --- | --- |
| XP from block break, block place, mob kill, fishing, crafting, smelting, playtime | works |
| Missions: `BLOCK_BREAK`, `BLOCK_PLACE`, `MOB_KILL`, `FISH_CATCH`, `CRAFT`, `SMELT`, `PLAY_TIME`, `ENCHANT`, `TAME`, `BREED` | works |
| Daily / weekly / seasonal resets | works |
| Level curve (exponential or linear, capped) | works |
| Free and premium tracks, per-level rewards | works |
| Reward types: item, command, permission, money (Vault) | works |
| GUI: main menu, mission list, reward tracks with paging and claiming | works |
| Storage: YAML (one file per player) or SQLite | works |
| `/bp admin` commands: reload, validate, season create/activate/list, xp, level, premium, reset | works |
| MCP server: 14 tools, validation before every write, atomic writes with `.bak` | works |
| Unit tests: plugin parsers, level curve, both storages; MCP validation and protocol | 18 + 13 tests green |
| Verified on a real Paper 1.21.4 server | plugin loads, commands run, SQLite and YAML both start clean |
| Verified in the GUI with a real client (mineflayer, same protocol as vanilla) | `/bp` opens a 54 slot chest, buttons on their slots, claims executed, premium locked for a normal player, progress survived a restart |

## GUI, checked against a real client

A bot joined a live Paper server and read the inventory the server sends (the same packets a vanilla
client draws). What it saw:

| Slot | Item | Name in the packet | State |
| --- | --- | --- | --- |
| 4 | player head | `FranBot` (gold) with level, XP bar and missions in the lore | info |
| 20 | writable book | `Missions` (yellow), lore "Daily, weekly and seasonal missions." | opens the mission list |
| 22 | chest | `Free rewards` (gold), lore "Claim your free track rewards." | opens the free track |
| 24 | ender chest | `Premium rewards` | opens the premium track |
| 40 | barrier | `Close` | closes |
| 49 | nether star | season name, id and end date | info |
| rest | gray stained glass pane | blank | filler, clicks cancelled |

Clicking a level claimed it: "Claimed level 2 rewards (free)" and the iron ingots appeared in the
bot's inventory; level 3, a console command reward, reported "Claimed level 3 rewards (free)".
A normal player on the premium track got "The premium track is locked for you."

After stopping and restarting the server, the bot reconnected and the same clicks answered "You
already claimed that level", so progress and claims survive a restart.

There is no pixel screenshot in this README yet: a bot reads the inventory but does not render it.
That needs the vanilla client under a virtual display, which is not wired up here.

## What is not done yet

These are the honest gaps, in the order they matter for selling it:

- **No in-game editor for missions and rewards.** Everything is YAML or MCP. Admins will expect a
  menu-driven editor.
- **Premium has no purchase flow.** It is a per-player flag (`/bp admin premium give`) plus an
  optional permission (`battlepass.premium`). There is no built-in checkout; you wire it to your
  store plugin (Tebex, CraftingStore, ...) or grant the permission with a rank.
- **No PlaceholderAPI placeholders** (`%battlepass_level%` and friends) and no leaderboard.
- **Permissions rewards need LuckPerms.** Without it the permission is granted for the session only,
  and the console warns.
- **Money rewards need Vault** with an economy provider. Without it the claim is refused with a
  message instead of half-granting the level.
- **No season rollover automation.** Ending a season is `season create` + `season activate`; old
  progress stays in storage, keyed by season, but nothing archives or reports it.
- **MCP server has no HTTP transport and no auth.** It speaks stdio only, so it is local by design.
- **No pixel screenshot of the GUI.** The menu is verified by reading the inventory packets from a
  real client (table above), not by rendering it.
- **No automated GUI test.** The bot run above is a manual script (`scripts/gui-check.mjs` style),
  not part of `./gradlew build`.

## Requirements

- Paper (or a Paper fork) 1.21.x, Java 21
- Gradle is **not** needed to use it: build with the included wrapper
- Optional: Vault + an economy plugin (money rewards), LuckPerms (persistent permission rewards)

## Install

1. Build the jar:

   ```bash
   cd plugin
   ./gradlew build
   # -> build/libs/battlepass-ai-0.1.0.jar
   ```

2. Drop it in `plugins/` and start the server once. It creates:

   ```
   plugins/BattlePass/
     config.yml
     seasons/season-1.yml
     playerdata/            (YAML storage)
   ```

3. Edit `config.yml` or `seasons/*.yml`, then `/bp admin reload`. Or point the MCP server at the
   folder and let your AI do it.

## Try it in three steps

1. `/bp` in game: the menu opens with your level, XP bar and the two reward tracks.
2. Break some blocks, kill a mob, catch a fish: XP and mission progress move, and completed missions
   pay out.
3. `/bp admin season create season-2 "Season 2"` then `/bp admin season activate season-2`: the
   plugin switches seasons and keeps the old progress under its own key.

## Commands

| Command | What it does |
| --- | --- |
| `/bp` | open the menu |
| `/bp missions` | mission list with progress |
| `/bp rewards [free\|premium]` | reward track |
| `/bp claim <level> [premium]` | claim one level |
| `/bp admin reload` | reload config and seasons (keeps the old config if the new one is invalid) |
| `/bp admin validate` | check every file and report problems |
| `/bp admin season create <id> [name]` | new season file from the starter template |
| `/bp admin season activate <id>` | switch the active season (persisted to config.yml) |
| `/bp admin season list` | list seasons |
| `/bp admin xp give\|set <player> <amount>` | grant or set XP |
| `/bp admin level set <player> <level>` | set a level |
| `/bp admin premium give\|take <player>` | premium track for one player |
| `/bp admin reset <player>` | wipe this season's progress for a player |

Permissions: `battlepass.use` (default true), `battlepass.premium` (default false),
`battlepass.admin` (default op).

## Configuration

`config.yml` covers storage, the active season, the level curve, XP per action, multipliers,
premium unlock, GUI and messages. `seasons/<id>.yml` holds the missions and the two reward tracks.

A mission:

```yaml
- id: daily_mine_64
  name: "&eStonebreaker"
  description: "Mine 64 stone blocks"
  type: BLOCK_BREAK
  reset: DAILY
  amount: 64
  xp: 250
  targets: [STONE, COBBLESTONE, DEEPSLATE]
```

A reward:

```yaml
rewards:
  premium:
    "5":
      - type: MONEY
        amount: 1000
      - type: PERMISSION
        permission: battlepass.cosmetic.ember
        duration-days: 30
      - type: COMMAND
        command: "give {player} elytra 1"
        as: CONSOLE
```

## The AI layer

`mcp/` is an MCP server (TypeScript, official SDK) that edits the plugin's own files.

```bash
cd mcp
npm install
npm run build
```

Point it at the plugin folder, either with `BATTLEPASS_DATA_DIR` or `--data-dir`:

```json
{
  "mcpServers": {
    "battlepass": {
      "command": "node",
      "args": ["/absolute/path/to/battlepass-ai/mcp/dist/index.js"],
      "env": {
        "BATTLEPASS_DATA_DIR": "/absolute/path/to/server/plugins/BattlePass"
      }
    }
  }
}
```

Tools:

| Tool | What it does |
| --- | --- |
| `get_config_summary` | active season, seasons with counts, level curve, XP per action |
| `list_missions` | missions, filtered by reset period or type |
| `upsert_mission` | create or update a mission by id |
| `delete_mission` | remove a mission |
| `list_rewards` | rewards by track and level |
| `set_level_rewards` | replace every reward at one level |
| `add_reward` / `delete_reward` | append or remove a single reward |
| `set_action_xp` | XP per block break, mob kill, fish, craft, smelt, playtime... |
| `set_leveling` | curve for config.yml or one season |
| `create_season` | new season file, optionally activated |
| `activate_season` | switch the active season |
| `validate_config` | check everything without writing |
| `read_config_file` | raw text of a config or season file |

Safety rules the server follows:

- every write is validated first; if the result would not load, nothing is written and the issues
  are returned
- writes are atomic (temp file + rename) and the previous file is kept as `<name>.yml.bak`
- comments and formatting in untouched parts of the YAML survive
- the server only writes inside the plugin folder

The plugin does not need to be restarted: `/bp admin reload` applies whatever the AI wrote. The
plugin validates again on load and keeps the previous config if the file is broken.

## Development

```bash
cd plugin && ./gradlew build     # compile, run 18 tests, produce the jar
cd mcp && npm test               # build, run 13 tests (validation + MCP protocol over stdio)
```

`schema/examples/` holds shared fixtures: the same season files are parsed by the plugin's JUnit
suite and validated by the MCP suite, so the writer and the reader cannot drift apart.

Layout:

```
plugin/            Paper plugin (Java 21, Gradle, Paper API 1.21.4)
  src/main/java/dev/franprz/battlepass/
    config/        parsers (no Bukkit imports, so they are unit tested)
    model/         season, mission, reward, player progress
    storage/       YAML and SQLite backends
    service/       seasons, progress, rewards, Vault hook
    gui/           menus
    listener/      gameplay events and the playtime tick
  src/test/java/   parser, level curve and storage tests
mcp/               MCP server (TypeScript, official SDK)
  src/             workspace, validation, tools, stdio server
  test/            validation + protocol tests
schema/examples/   shared fixtures used by both test suites
```

## License

MIT.
