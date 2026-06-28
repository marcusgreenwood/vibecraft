package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.vibecraft.Vibecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ArenaManager {

    private static final String CONFIG_PATH = "config/vibecraft_arena.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ArenaManager instance;

    // Saved original positions registry
    private final Map<UUID, SavedPosition> savedPositions = new ConcurrentHashMap<>();

    // Config variables
    private String world = "minecraft:overworld";

    private double posAX = 0.0;
    private double posAY = 80.0;
    private double posAZ = 0.0;
    private float posAYaw = 0.0f;
    private float posAPitch = 0.0f;

    private double posBX = 10.0;
    private double posBY = 80.0;
    private double posBZ = 0.0;
    private float posBYaw = 180.0f;
    private float posBPitch = 0.0f;

    public static class SavedPosition {
        public String worldId;
        public double x, y, z;
        public float yaw, pitch;

        public SavedPosition() {}

        public SavedPosition(String worldId, double x, double y, double z, float yaw, float pitch) {
            this.worldId = worldId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }

    private ArenaManager() {
        loadConfig();
    }

    public static synchronized ArenaManager getInstance() {
        if (instance == null) {
            instance = new ArenaManager();
        }
        return instance;
    }

    // --- Position Backups ---

    public void savePosition(ServerPlayer player) {
        if (player == null) return;
        String wId = player.level().dimension().location().toString();
        savedPositions.put(player.getUUID(), new SavedPosition(wId, player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        Vibecraft.LOGGER.info("Saved original position for player {}", player.getName().getString());
    }

    public void restorePosition(ServerPlayer player) {
        if (player == null) return;
        SavedPosition pos = savedPositions.remove(player.getUUID());
        if (pos == null) {
            // Fallback to Spawn if no backup was found
            teleportToSpawnWorld(player);
            return;
        }

        player.getServer().execute(() -> {
            try {
                net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> worldKey = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.ResourceLocation.parse(pos.worldId)
                );
                ServerLevel targetLevel = player.getServer().getLevel(worldKey);
                if (targetLevel != null) {
                    player.teleportTo(targetLevel, pos.x, pos.y, pos.z, pos.yaw, pos.pitch);
                    player.sendSystemMessage(Component.literal("You have been returned to your original position.").withStyle(ChatFormatting.GREEN));
                } else {
                    teleportToSpawnWorld(player);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to restore position for " + player.getName().getString(), e);
                teleportToSpawnWorld(player);
            }
        });
    }

    public void teleportToSpawnWorld(ServerPlayer player) {
        player.getServer().execute(() -> {
            ServerLevel spawnLevel = player.getServer().getLevel(net.minecraft.world.level.Level.OVERWORLD);
            if (spawnLevel != null) {
                BlockPos spawnPos = spawnLevel.getSharedSpawnPos();
                player.teleportTo(spawnLevel, spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, player.getYRot(), player.getXRot());
                player.sendSystemMessage(Component.literal("Your saved position was not found. You have been teleported to the world spawn.").withStyle(ChatFormatting.YELLOW));
            }
        });
    }

    public boolean hasSavedPosition(UUID uuid) {
        return savedPositions.containsKey(uuid);
    }

    public void removeSavedPosition(UUID uuid) {
        savedPositions.remove(uuid);
    }

    // --- Warp Action ---

    public void warpPlayersToArena(ServerPlayer playerA, ServerPlayer playerB) {
        var server = com.vibecraft.Vibecraft.server;
        if (server == null) return;

        server.execute(() -> {
            try {
                net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> worldKey = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.ResourceLocation.parse(world)
                );
                ServerLevel arenaLevel = server.getLevel(worldKey);
                if (arenaLevel == null) {
                    arenaLevel = server.getLevel(net.minecraft.world.level.Level.OVERWORLD); // Fallback
                }

                if (arenaLevel != null) {
                    playerA.teleportTo(arenaLevel, posAX, posAY, posAZ, posAYaw, posAPitch);
                    playerB.teleportTo(arenaLevel, posBX, posBY, posBZ, posBYaw, posBPitch);

                    playerA.sendSystemMessage(Component.literal("[Arena] You have been warped to Position A. Prepare for battle!").withStyle(ChatFormatting.LIGHT_PURPLE));
                    playerB.sendSystemMessage(Component.literal("[Arena] You have been warped to Position B. Prepare for battle!").withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to warp players to arena", e);
            }
        });
    }

    // --- Admin Settings ---

    public synchronized void setPositionA(ServerPlayer player) {
        this.world = player.level().dimension().location().toString();
        this.posAX = player.getX();
        this.posAY = player.getY();
        this.posAZ = player.getZ();
        this.posAYaw = player.getYRot();
        this.posAPitch = player.getXRot();
        saveConfig();
        player.sendSystemMessage(Component.literal("[Arena] Position A has been set to your current location.").withStyle(ChatFormatting.GREEN));
    }

    public synchronized void setPositionB(ServerPlayer player) {
        this.world = player.level().dimension().location().toString();
        this.posBX = player.getX();
        this.posBY = player.getY();
        this.posBZ = player.getZ();
        this.posBYaw = player.getYRot();
        this.posBPitch = player.getXRot();
        saveConfig();
        player.sendSystemMessage(Component.literal("[Arena] Position B has been set to your current location.").withStyle(ChatFormatting.GREEN));
    }

    // --- Loading & Saving ---

    private synchronized void loadConfig() {
        try {
            File file = new File(CONFIG_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveConfig();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                ArenaManager loaded = GSON.fromJson(reader, ArenaManager.class);
                if (loaded != null) {
                    this.world = loaded.world;
                    this.posAX = loaded.posAX;
                    this.posAY = loaded.posAY;
                    this.posAZ = loaded.posAZ;
                    this.posAYaw = loaded.posAYaw;
                    this.posAPitch = loaded.posAPitch;
                    this.posBX = loaded.posBX;
                    this.posBY = loaded.posBY;
                    this.posBZ = loaded.posBZ;
                    this.posBYaw = loaded.posBYaw;
                    this.posBPitch = loaded.posBPitch;
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load arena config", e);
        }
    }

    private synchronized void saveConfig() {
        try {
            File file = new File(CONFIG_PATH);
            file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(this, writer);
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to save arena config", e);
        }
    }
}
