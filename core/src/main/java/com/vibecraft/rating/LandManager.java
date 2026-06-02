package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.vibecraft.Vibecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class LandManager {
    private static final String CONFIG_PATH = "config/vibecraft_lands.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static LandManager instance = new LandManager();

    // Key: "worldId:chunkX:chunkZ", Value: OwnerInfo (UUID, OwnerName)
    public static class OwnerInfo {
        public String ownerUuid;
        public String ownerName;

        public OwnerInfo() {}

        public OwnerInfo(UUID uuid, String name) {
            this.ownerUuid = uuid.toString();
            this.ownerName = name;
        }
    }

    private Map<String, OwnerInfo> claimedLands = new HashMap<>();
    private final java.util.concurrent.ExecutorService ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();

    private LandManager() {
        loadData();
    }

    public static LandManager getInstance() {
        return instance;
    }

    public synchronized void loadData() {
        try {
            File file = new File(CONFIG_PATH);
            if (file.exists()) {
                try (FileReader reader = new FileReader(file)) {
                    Type type = new TypeToken<Map<String, OwnerInfo>>() {}.getType();
                    Map<String, OwnerInfo> loaded = GSON.fromJson(reader, type);
                    if (loaded != null) {
                        claimedLands = loaded;
                    }
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load land database", e);
        }
    }

    public synchronized void saveData() {
        final Map<String, OwnerInfo> snapshot = new HashMap<>();
        for (Map.Entry<String, OwnerInfo> entry : claimedLands.entrySet()) {
            OwnerInfo info = entry.getValue();
            OwnerInfo copy = new OwnerInfo();
            copy.ownerUuid = info.ownerUuid;
            copy.ownerName = info.ownerName;
            snapshot.put(entry.getKey(), copy);
        }
        ioExecutor.submit(() -> {
            try {
                File file = new File(CONFIG_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save land database asynchronously", e);
            }
        });
    }

    private String getChunkKey(String worldId, int chunkX, int chunkZ) {
        return worldId + ":" + chunkX + ":" + chunkZ;
    }

    public synchronized OwnerInfo getOwnerInfo(String worldId, int chunkX, int chunkZ) {
        return claimedLands.get(getChunkKey(worldId, chunkX, chunkZ));
    }

    public synchronized boolean isOwned(String worldId, int chunkX, int chunkZ) {
        return claimedLands.containsKey(getChunkKey(worldId, chunkX, chunkZ));
    }

    public synchronized boolean claimChunk(String worldId, int chunkX, int chunkZ, UUID playerUuid, String playerName) {
        String key = getChunkKey(worldId, chunkX, chunkZ);
        if (claimedLands.containsKey(key)) {
            return false; // Already owned
        }
        claimedLands.put(key, new OwnerInfo(playerUuid, playerName));
        saveData();
        return true;
    }

    public synchronized boolean unclaimChunk(String worldId, int chunkX, int chunkZ) {
        String key = getChunkKey(worldId, chunkX, chunkZ);
        if (claimedLands.remove(key) != null) {
            saveData();
            return true;
        }
        return false;
    }

    public boolean canModify(Player player, Level level, BlockPos pos) {
        if (player != null && player.hasPermissions(2)) {
            return true; // OP can modify without restriction
        }

        String worldId = level.dimension().location().toString();
        ChunkPos chunkPos = new ChunkPos(pos);
        OwnerInfo owner = getOwnerInfo(worldId, chunkPos.x, chunkPos.z);

        if (owner == null) {
            return true; // Unowned chunk can be modified by anyone
        }

        if (player == null) {
            return false; // No player associated, cannot modify owned lands
        }

        return player.getUUID().toString().equalsIgnoreCase(owner.ownerUuid);
    }
}
