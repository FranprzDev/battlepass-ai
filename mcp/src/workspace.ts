import fs from 'node:fs';
import path from 'node:path';
import { Document, parseDocument } from 'yaml';
import { ID_PATTERN, isRecord } from './types.js';

/**
 * The plugin's data folder: config.yml plus seasons/*.yml.
 *
 * Reads and writes stay inside this folder, writes are atomic (temp file + rename) and the
 * previous version of every file is kept as `<name>.yml.bak`.
 */
export class Workspace {
  readonly dataDir: string;

  constructor(dataDir: string) {
    this.dataDir = path.resolve(dataDir);
  }

  /** Resolves the data folder from an explicit path, the environment, or the server layout. */
  static resolve(explicit?: string): Workspace {
    const dir =
      explicit ??
      process.env.BATTLEPASS_DATA_DIR ??
      path.join(process.cwd(), 'plugins', 'BattlePass');
    const workspace = new Workspace(dir);
    if (!fs.existsSync(workspace.configPath)) {
      throw new Error(
        `config.yml not found in ${workspace.dataDir}. Point BATTLEPASS_DATA_DIR (or --data-dir) at the plugin folder, usually <server>/plugins/BattlePass.`,
      );
    }
    return workspace;
  }

  get configPath(): string {
    return path.join(this.dataDir, 'config.yml');
  }

  readConfig(): Document {
    return this.readDocument(this.configPath);
  }

  configJson(): Record<string, unknown> {
    const value = this.readConfig().toJS();
    return isRecord(value) ? value : {};
  }

  activeSeasonId(): string | null {
    const season = this.configJson().season;
    if (isRecord(season) && typeof season.active === 'string') {
      return season.active;
    }
    return null;
  }

  seasonDirectory(): string {
    const season = this.configJson().season;
    if (isRecord(season) && typeof season.directory === 'string' && season.directory.trim() !== '') {
      return season.directory;
    }
    return 'seasons';
  }

  seasonsPath(): string {
    return path.join(this.dataDir, this.seasonDirectory());
  }

  listSeasonIds(): string[] {
    const dir = this.seasonsPath();
    if (!fs.existsSync(dir)) {
      return [];
    }
    return fs
      .readdirSync(dir)
      .filter((name) => name.endsWith('.yml'))
      .map((name) => name.slice(0, -4))
      .filter((id) => ID_PATTERN.test(id))
      .sort();
  }

  seasonPath(id: string): string {
    if (!ID_PATTERN.test(id)) {
      throw new Error(`invalid season id '${id}'`);
    }
    return path.join(this.seasonsPath(), `${id}.yml`);
  }

  readSeason(id: string): Document {
    const file = this.seasonPath(id);
    if (!fs.existsSync(file)) {
      throw new Error(`season '${id}' does not exist (looked in ${file})`);
    }
    return this.readDocument(file);
  }

  seasonJson(id: string): Record<string, unknown> {
    const value = this.readSeason(id).toJS();
    return isRecord(value) ? value : {};
  }

  readDocument(file: string): Document {
    const text = fs.readFileSync(file, 'utf8');
    const doc = parseDocument(text);
    if (doc.errors.length > 0) {
      throw new Error(`${file} is not valid YAML: ${doc.errors[0].message}`);
    }
    return doc;
  }

  writeConfig(doc: Document): void {
    this.writeDocument(this.configPath, doc);
  }

  writeSeason(id: string, doc: Document): void {
    this.writeDocument(this.seasonPath(id), doc);
  }

  writeDocument(file: string, doc: Document): void {
    const resolved = path.resolve(file);
    if (!resolved.startsWith(this.dataDir + path.sep)) {
      throw new Error(`refusing to write outside the plugin folder: ${resolved}`);
    }
    fs.mkdirSync(path.dirname(resolved), { recursive: true });
    const text = doc.toString({ lineWidth: 0 });
    const temp = `${resolved}.tmp`;
    fs.writeFileSync(temp, text, 'utf8');
    if (fs.existsSync(resolved)) {
      fs.copyFileSync(resolved, `${resolved}.bak`);
    }
    fs.renameSync(temp, resolved);
  }
}
