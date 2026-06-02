package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

public class SpawnProtectionManager {
    private static final String CONFIG_PATH = "config/vibecraft_spawn_protection.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LoggerFactory.getLogger("Vibecraft-SpawnProtection");

    public static class ProtectionConfig {
        public boolean enabled = true;
        public int radius = 16;
        public double centerX = 0.0;
        public double centerY = 0.0;
        public double centerZ = 0.0;
        public String worldId = "minecraft:overworld";
    }

    private static ProtectionConfig config = new ProtectionConfig();

    static {
        loadConfig();
    }

    public static synchronized void loadConfig() {
        try {
            File file = new File(CONFIG_PATH);
            if (file.exists()) {
                try (FileReader reader = new FileReader(file)) {
                    ProtectionConfig loaded = GSON.fromJson(reader, ProtectionConfig.class);
                    if (loaded != null) {
                        config = loaded;
                    }
                }
            } else {
                saveConfig();
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load spawn protection configuration", e);
        }
    }

    public static synchronized void saveConfig() {
        try {
            File file = new File(CONFIG_PATH);
            file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(config, writer);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to save spawn protection configuration", e);
        }
    }

    public static boolean isProtected(Level level, BlockPos pos, Player player) {
        if (!config.enabled) {
            return false;
        }

        // OP players (permission level 2+) bypass protection
        if (player != null && player.hasPermissions(2)) {
            return false;
        }

        // World dimension check
        String currentWorldId = level.dimension().location().toString();
        if (!currentWorldId.equalsIgnoreCase(config.worldId)) {
            return false;
        }

        double cx = config.centerX;
        double cz = config.centerZ;

        // Fall back to world spawn if no custom center is set
        if (cx == 0.0 && cz == 0.0) {
            BlockPos spawnPos = level.getSharedSpawnPos();
            cx = spawnPos.getX();
            cz = spawnPos.getZ();
        }

        double dx = pos.getX() - cx;
        double dz = pos.getZ() - cz;

        // Circular range check (dx^2 + dz^2 <= radius^2)
        return (dx * dx + dz * dz) <= ((double) config.radius * config.radius);
    }

    public static boolean isEnabled() {
        return config.enabled;
    }

    public static void setEnabled(boolean enabled) {
        config.enabled = enabled;
        saveConfig();
    }

    public static int getRadius() {
        return config.radius;
    }

    public static void setRadius(int radius) {
        config.radius = radius;
        saveConfig();
    }

    public static double getCenterX() {
        return config.centerX;
    }

    public static double getCenterY() {
        return config.centerY;
    }

    public static double getCenterZ() {
        return config.centerZ;
    }

    public static String getWorldId() {
        return config.worldId;
    }

    public static void setCenter(double x, double y, double z, String worldId) {
        config.centerX = x;
        config.centerY = y;
        config.centerZ = z;
        config.worldId = worldId;
        saveConfig();
    }
}
