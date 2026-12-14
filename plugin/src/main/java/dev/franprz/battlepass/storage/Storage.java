package dev.franprz.battlepass.storage;

import dev.franprz.battlepass.model.PlayerProgress;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Persistence backend. All methods may be called from an async thread. */
public interface Storage extends AutoCloseable {

    void init() throws Exception;

    /** Every stored player, keyed by player UUID and then by season id. */
    Map<UUID, Map<String, PlayerProgress>> loadAll();

    /** One player's progress for every season they have played. */
    Map<String, PlayerProgress> load(UUID uuid);

    void save(PlayerProgress progress);

    void saveAll(Collection<PlayerProgress> progress);

    void delete(UUID uuid, String seasonId);

    /** Short description for the console, e.g. {@code sqlite (battlepass.db)}. */
    String describe();

    @Override
    void close();
}
