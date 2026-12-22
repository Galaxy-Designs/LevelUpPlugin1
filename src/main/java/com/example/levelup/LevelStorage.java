package com.example.levelup;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

final class LevelStorage {
    private final File file;
    private final YamlConfiguration data;
    private final int pluginStartingLevel;

    LevelStorage(LevelUpPlugin plugin) {
        pluginStartingLevel = Math.max(0, plugin.getConfig().getInt("starting-level", 0));
        file = new File(plugin.getDataFolder(), "levels.yml");
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            throw new IllegalStateException("Could not create plugin data folder");
        }
        data = YamlConfiguration.loadConfiguration(file);
    }

    int getLevel(UUID uuid) {
        return Math.max(0, data.getInt(uuid.toString(), pluginStartingLevel));
    }

    void setLevel(UUID uuid, int level) {
        data.set(uuid.toString(), level);
        try {
            data.save(file);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save levels.yml", ex);
        }
    }
}
