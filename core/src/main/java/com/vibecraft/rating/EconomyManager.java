package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.vibecraft.Vibecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Core manager class for the Vibecraft in-game economy system, handling all shop transactions,
 * reward distributions, and player balance management.
 * <p>
 * Implemented as a singleton pattern. All shop/trade operations, item reward payouts, and player
 * balance storage are handled here. Built with a Thread-Safe structure using a dedicated IO executor
 * to prevent Race Conditions with the 3-way scoreboard sync API.
 * </p>
 */
public class EconomyManager {

    private static final String FILE_PATH = "config/vibecraft_economy.json";
    private static final String BALANCES_FILE_PATH = "config/vibecraft_balances.json";
    private static final String USED_VOUCHERS_FILE_PATH = "config/vibecraft_used_vouchers.json";
    private static final String SYSTEM_TITLES_FILE_PATH = "config/vibecraft_system_titles.json";
    private static final String PLAYER_UNLOCKED_TITLES_FILE_PATH = "config/vibecraft_player_unlocked_titles.json";
    private static final String EQUIPPED_TITLES_FILE_PATH = "config/vibecraft_equipped_titles.json";
    private static final String HUD_SETTINGS_FILE_PATH = "config/vibecraft_hud_settings.json";
    private static final String HUD_OFFSET_X_FILE_PATH = "config/vibecraft_hud_offset_x.json";
    private static final String HUD_OFFSET_Y_FILE_PATH = "config/vibecraft_hud_offset_y.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static EconomyManager instance;
    private final java.util.concurrent.ExecutorService ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();

    // Config options with standard default values
    private int rewardMoneyForWildVictory = 10;
    private int rewardMoneyForTrainerVictory = 100;
    private int rewardMoneyForFriendlyPvPVictory = 50;
    private int rewardMoneyForRatedVictory = 500;

    // Native balances storage map
    private final Map<UUID, Integer> balances = new ConcurrentHashMap<>();

    // Used vouchers tracking registry with timestamp to avoid storage bloat (Task: Used Voucher Cleanup)
    private final Map<String, Long> usedVouchersMap = new ConcurrentHashMap<>();

    // System-registered official title registry (ID -> display text with formatting codes)
    private final Map<String, String> systemTitles = new ConcurrentHashMap<>();

    // Per-player unlocked title list (UUID -> Set of unlocked title IDs)
    private final Map<UUID, Set<String>> playerUnlockedTitles = new ConcurrentHashMap<>();

    // Currently equipped title ID per player (UUID -> equipped title ID)
    private final Map<UUID, String> equippedTitles = new ConcurrentHashMap<>();

    // Player premium HUD rendering configurations map
    private final Map<UUID, Boolean> hudSettings = new ConcurrentHashMap<>();

    // Per-player HUD custom position offset coordinates (default X: 8, Y: 8)
    private final Map<UUID, Integer> hudOffsetX = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> hudOffsetY = new ConcurrentHashMap<>();

    private EconomyManager() {
        loadConfig();
        loadBalances();
        loadUsedVouchers();
        loadSystemTitles();
        loadPlayerUnlockedTitles();
        loadEquippedTitles();
        loadHudSettings();
        loadHudOffsets();
    }

    /**
     * Returns the singleton instance of EconomyManager.
     *
     * @return the singleton EconomyManager instance
     */
    public static synchronized EconomyManager getInstance() {
        if (instance == null) {
            instance = new EconomyManager();
        }
        return instance;
    }

    // --- Native Balance APIs ---

    public int getBalance(UUID uuid) {
        return balances.getOrDefault(uuid, 0);
    }

    public synchronized void setBalance(UUID uuid, int amount) {
        int old = getBalance(uuid);
        int clamped = Math.max(0, amount);
        balances.put(uuid, clamped);
        saveBalances();

        // Trigger immediate HUD delta animation
        HudBalanceManager.triggerUpdate(uuid, clamped - old);
    }

    public synchronized boolean addBalance(UUID uuid, int amount) {
        if (amount < 0) return false;
        int current = getBalance(uuid);
        balances.put(uuid, current + amount);
        saveBalances();

        // Trigger immediate HUD delta animation
        HudBalanceManager.triggerUpdate(uuid, amount);
        return true;
    }

    public synchronized boolean subtractBalance(UUID uuid, int amount) {
        if (amount < 0) return false;
        int current = getBalance(uuid);
        if (current < amount) return false;
        balances.put(uuid, current - amount);
        saveBalances();

        // Trigger immediate HUD delta animation
        HudBalanceManager.triggerUpdate(uuid, -amount);
        return true;
    }

    public synchronized boolean transfer(UUID from, UUID to, int amount) {
        if (amount <= 0 || getBalance(from) < amount) return false;
        subtractBalance(from, amount);
        addBalance(to, amount);
        return true;
    }

    // --- Used Vouchers Verification ---

    public synchronized boolean isVoucherUsed(String id) {
        return usedVouchersMap.containsKey(id);
    }

    public synchronized void markVoucherUsed(String id) {
        if (id == null || id.isEmpty()) return;
        usedVouchersMap.put(id, System.currentTimeMillis());
        saveUsedVouchers();
    }

    // --- Collectible Title Core APIs ---

    public synchronized void createSystemTitle(String titleId, String rawText) {
        if (titleId == null || titleId.isEmpty() || rawText == null || rawText.isEmpty()) return;
        systemTitles.put(titleId, rawText);
        saveSystemTitles();
    }

    public synchronized void deleteSystemTitle(String titleId) {
        if (titleId == null) return;
        systemTitles.remove(titleId);
        saveSystemTitles();

        // If someone had this title equipped, remove it
        for (Map.Entry<UUID, String> entry : equippedTitles.entrySet()) {
            if (entry.getValue().equals(titleId)) {
                equippedTitles.remove(entry.getKey());
                if (Vibecraft.server != null) {
                    ServerPlayer player = Vibecraft.server.getPlayerList().getPlayer(entry.getKey());
                    if (player != null) {
                        clearScoreboardTeam(player);
                    }
                }
            }
        }
        saveEquippedTitles();
    }

    public Map<String, String> getSystemTitles() {
        return Collections.unmodifiableMap(systemTitles);
    }

    public synchronized void grantPlayerTitle(UUID uuid, String titleId) {
        if (titleId == null || !systemTitles.containsKey(titleId)) return;
        Set<String> titles = playerUnlockedTitles.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet());
        titles.add(titleId);
        savePlayerUnlockedTitles();
    }

    public synchronized void revokePlayerTitle(UUID uuid, String titleId) {
        if (titleId == null) return;
        Set<String> titles = playerUnlockedTitles.get(uuid);
        if (titles != null) {
            titles.remove(titleId);
            savePlayerUnlockedTitles();
        }

        String equipped = equippedTitles.get(uuid);
        if (titleId.equals(equipped)) {
            equippedTitles.remove(uuid);
            saveEquippedTitles();

            if (Vibecraft.server != null) {
                ServerPlayer player = Vibecraft.server.getPlayerList().getPlayer(uuid);
                if (player != null) {
                    clearScoreboardTeam(player);
                }
            }
        }
    }

    public Set<String> getPlayerUnlockedTitles(UUID uuid) {
        return playerUnlockedTitles.getOrDefault(uuid, Collections.emptySet());
    }

    public String getEquippedTitleId(UUID uuid) {
        return equippedTitles.getOrDefault(uuid, "");
    }

    public String getEquippedTitleText(UUID uuid) {
        String titleId = getEquippedTitleId(uuid);
        if (titleId.isEmpty()) return "";
        return systemTitles.getOrDefault(titleId, "");
    }

    public synchronized boolean equipTitle(ServerPlayer player, String titleId) {
        UUID uuid = player.getUUID();
        Set<String> unlocked = getPlayerUnlockedTitles(uuid);

        if (!unlocked.contains(titleId) || !systemTitles.containsKey(titleId)) {
            return false;
        }

        equippedTitles.put(uuid, titleId);
        saveEquippedTitles();

        syncPlayerScoreboardTeam(player);
        return true;
    }

    public synchronized void unequipTitle(ServerPlayer player) {
        equippedTitles.remove(player.getUUID());
        saveEquippedTitles();
        clearScoreboardTeam(player);
    }

    // --- 3-Way Scoreboard Sync Mechanics ---

    public void syncPlayerScoreboardTeam(ServerPlayer player) {
        try {
            String titleText = getEquippedTitleText(player.getUUID());
            Scoreboard scoreboard = player.getServer().getScoreboard();
            String teamName = player.getScoreboardName();
            PlayerTeam team = scoreboard.getPlayerTeam(teamName);

            if (team == null) {
                team = scoreboard.addPlayerTeam(teamName);
            }

            scoreboard.addPlayerToTeam(player.getScoreboardName(), team);

            if (titleText.isEmpty()) {
                team.setPlayerPrefix(Component.empty());
            } else {
                String prefixStr = " " + titleText.replace('&', '§') + " ";
                team.setPlayerPrefix(Component.literal(prefixStr));
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to sync 3-Way Scoreboard Team Prefix for " + player.getName().getString(), e);
        }
    }

    public void clearScoreboardTeam(ServerPlayer player) {
        try {
            Scoreboard scoreboard = player.getServer().getScoreboard();
            String teamName = player.getScoreboardName();
            PlayerTeam team = scoreboard.getPlayerTeam(teamName);
            if (team != null) {
                team.setPlayerPrefix(Component.empty());
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to clear Scoreboard Team Prefix for " + player.getName().getString(), e);
        }
    }

    // --- Custom HUD Layout Offsets (X, Y) ---

    public int getHudOffsetX(UUID uuid) {
        return hudOffsetX.getOrDefault(uuid, 8); // Default X: 8
    }

    public int getHudOffsetY(UUID uuid) {
        return hudOffsetY.getOrDefault(uuid, 8); // Default Y: 8
    }

    public synchronized void setHudOffset(UUID uuid, int x, int y) {
        hudOffsetX.put(uuid, x);
        hudOffsetY.put(uuid, y);
        saveHudOffsets();
    }

    // --- Premium HUD Settings APIs ---

    public boolean isHudEnabled(UUID uuid) {
        return hudSettings.getOrDefault(uuid, true);
    }

    public synchronized void setHudEnabled(UUID uuid, boolean enabled) {
        hudSettings.put(uuid, enabled);
        saveHudSettings();
    }

    // --- Gold Paper Voucher Check Utility ---

    public static boolean isGoldVoucher(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(net.minecraft.world.item.Items.PAPER)) return false;
        net.minecraft.world.item.component.CustomData customData = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (customData == null) return false;
        net.minecraft.nbt.CompoundTag nbt = customData.copyTag();
        return nbt.contains("voucherAmount");
    }

    // --- Reward Logic ---

    public void giveLevelBasedReward(ServerPlayer player, String battleType, double averageLevel) {
        try {
            if ("FRIENDLY_PVP".equalsIgnoreCase(battleType)) {
                // Friendly PVP battles give a fixed reward (default 50 Gold) instead of level-based scaling to prevent abuse.
                int friendlyReward = this.rewardMoneyForFriendlyPvPVictory;
                addBalance(player.getUUID(), friendlyReward);
                player.sendSystemMessage(Component.literal("[Friendly Battle Reward] ")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                    .append(Component.literal("You won a friendly PVP battle and received ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(String.format("%,d Gold", friendlyReward)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                    .append(Component.literal(" (Fixed reward to prevent abuse)").withStyle(ChatFormatting.GRAY)));
                return;
            }

            double multiplier = 1.0;
            String typeName = "";

            switch (battleType) {
                case "WILD":
                    multiplier = 1.0;
                    typeName = "Wild Pokemon Battle";
                    break;
                case "TRAINER":
                    multiplier = 2.0;
                    typeName = "Wild Trainer Battle";
                    break;
                case "RATED_PVP":
                    multiplier = 3.0;
                    typeName = "Rated PVP Battle";
                    break;
                default:
                    return; // Unknown or unrewarded battle type
            }

            int baseMin = Math.max(1, (int) Math.round(averageLevel * 5.0));
            int baseMax = Math.max(2, (int) Math.round(averageLevel * 15.0));

            java.util.Random random = new java.util.Random();
            int baseReward = baseMin + random.nextInt(baseMax - baseMin + 1);

            int finalReward = (int) Math.round(baseReward * multiplier);
            int minPossible = (int) Math.round(baseMin * multiplier);
            int maxPossible = (int) Math.round(baseMax * multiplier);

            addBalance(player.getUUID(), finalReward);

            player.sendSystemMessage(Component.literal("[Battle Victory Reward!] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(typeName + " (Avg. Lv. " + String.format("%.1f", averageLevel) + ") victory! Earned ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(String.format("%,d Gold", finalReward)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal("! ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("(Reward range: " + String.format("%,d", minPossible) + " ~ " + String.format("%,d", maxPossible) + " Gold)").withStyle(ChatFormatting.GRAY)));

        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to give level-based battle victory reward", e);
        }
    }

    // --- Loading & Saving ---

    private synchronized void loadConfig() {
        try {
            File file = new File(FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveConfig();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                EconomyManager loaded = GSON.fromJson(reader, EconomyManager.class);
                if (loaded != null) {
                    this.rewardMoneyForWildVictory = loaded.rewardMoneyForWildVictory;
                    this.rewardMoneyForTrainerVictory = loaded.rewardMoneyForTrainerVictory;
                    this.rewardMoneyForFriendlyPvPVictory = loaded.rewardMoneyForFriendlyPvPVictory;
                    this.rewardMoneyForRatedVictory = loaded.rewardMoneyForRatedVictory;
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load economy config", e);
        }
    }

    private synchronized void saveConfig() {
        try {
            File file = new File(FILE_PATH);
            file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(this, writer);
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to save economy config", e);
        }
    }

    private synchronized void loadBalances() {
        try {
            File file = new File(BALANCES_FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveBalances();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<ConcurrentHashMap<UUID, Integer>>() {}.getType();
                Map<UUID, Integer> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    balances.clear();
                    balances.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load economy balances", e);
        }
    }

    private synchronized void saveBalances() {
        final Map<UUID, Integer> snapshot = new HashMap<>(balances);
        ioExecutor.submit(() -> {
            try {
                File file = new File(BALANCES_FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save economy balances asynchronously", e);
            }
        });
    }

    public synchronized void cleanupExpiredVouchers() {
        long limit = System.currentTimeMillis() - 2592000000L; // 30 days (30 * 24 * 60 * 60 * 1000)
        boolean changed = false;
        java.util.Iterator<Map.Entry<String, Long>> it = usedVouchersMap.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Long> entry = it.next();
            if (entry.getValue() < limit) {
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            saveUsedVouchers();
        }
    }

    private synchronized void loadUsedVouchers() {
        try {
            File file = new File(USED_VOUCHERS_FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveUsedVouchers();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                String content = new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8);
                if (content.trim().startsWith("[")) {
                    // Legacy list format migration handler
                    Type type = new TypeToken<Set<String>>() {}.getType();
                    Set<String> legacy = GSON.fromJson(content, type);
                    usedVouchersMap.clear();
                    if (legacy != null) {
                        for (String id : legacy) {
                            usedVouchersMap.put(id, System.currentTimeMillis());
                        }
                    }
                    saveUsedVouchers();
                } else {
                    Type type = new TypeToken<ConcurrentHashMap<String, Long>>() {}.getType();
                    Map<String, Long> loaded = GSON.fromJson(content, type);
                    if (loaded != null) {
                        usedVouchersMap.clear();
                        usedVouchersMap.putAll(loaded);
                    }
                }
            }
            // Auto-cleanup entries older than 30 days on startup
            cleanupExpiredVouchers();
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load used vouchers registry", e);
        }
    }

    private synchronized void saveUsedVouchers() {
        final Map<String, Long> snapshot = new HashMap<>(usedVouchersMap);
        ioExecutor.submit(() -> {
            try {
                File file = new File(USED_VOUCHERS_FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save used vouchers registry asynchronously", e);
            }
        });
    }

    private synchronized void loadSystemTitles() {
        try {
            File file = new File(SYSTEM_TITLES_FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveSystemTitles();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<ConcurrentHashMap<String, String>>() {}.getType();
                Map<String, String> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    systemTitles.clear();
                    systemTitles.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load system titles", e);
        }
    }

    private synchronized void saveSystemTitles() {
        final Map<String, String> snapshot = new HashMap<>(systemTitles);
        ioExecutor.submit(() -> {
            try {
                File file = new File(SYSTEM_TITLES_FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save system titles asynchronously", e);
            }
        });
    }

    private synchronized void loadPlayerUnlockedTitles() {
        try {
            File file = new File(PLAYER_UNLOCKED_TITLES_FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                savePlayerUnlockedTitles();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<ConcurrentHashMap<UUID, Set<String>>>() {}.getType();
                Map<UUID, Set<String>> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    playerUnlockedTitles.clear();
                    playerUnlockedTitles.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load player unlocked titles", e);
        }
    }

    private synchronized void savePlayerUnlockedTitles() {
        final Map<UUID, Set<String>> snapshot = new HashMap<>();
        for (Map.Entry<UUID, Set<String>> entry : playerUnlockedTitles.entrySet()) {
            snapshot.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }
        ioExecutor.submit(() -> {
            try {
                File file = new File(PLAYER_UNLOCKED_TITLES_FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save player unlocked titles asynchronously", e);
            }
        });
    }

    private synchronized void loadEquippedTitles() {
        try {
            File file = new File(EQUIPPED_TITLES_FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveEquippedTitles();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<ConcurrentHashMap<UUID, String>>() {}.getType();
                Map<UUID, String> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    equippedTitles.clear();
                    equippedTitles.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load equipped titles", e);
        }
    }

    private synchronized void saveEquippedTitles() {
        final Map<UUID, String> snapshot = new HashMap<>(equippedTitles);
        ioExecutor.submit(() -> {
            try {
                File file = new File(EQUIPPED_TITLES_FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save equipped titles asynchronously", e);
            }
        });
    }

    private synchronized void loadHudOffsets() {
        try {
            File fileX = new File(HUD_OFFSET_X_FILE_PATH);
            if (fileX.exists()) {
                try (FileReader reader = new FileReader(fileX)) {
                    Type type = new TypeToken<ConcurrentHashMap<UUID, Integer>>() {}.getType();
                    Map<UUID, Integer> loaded = GSON.fromJson(reader, type);
                    if (loaded != null) {
                        hudOffsetX.clear();
                        hudOffsetX.putAll(loaded);
                    }
                }
            }
            File fileY = new File(HUD_OFFSET_Y_FILE_PATH);
            if (fileY.exists()) {
                try (FileReader reader = new FileReader(fileY)) {
                    Type type = new TypeToken<ConcurrentHashMap<UUID, Integer>>() {}.getType();
                    Map<UUID, Integer> loaded = GSON.fromJson(reader, type);
                    if (loaded != null) {
                        hudOffsetY.clear();
                        hudOffsetY.putAll(loaded);
                    }
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load HUD layout offsets", e);
        }
    }

    private synchronized void saveHudOffsets() {
        final Map<UUID, Integer> snapshotX = new HashMap<>(hudOffsetX);
        final Map<UUID, Integer> snapshotY = new HashMap<>(hudOffsetY);
        ioExecutor.submit(() -> {
            try {
                File fileX = new File(HUD_OFFSET_X_FILE_PATH);
                fileX.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(fileX)) {
                    GSON.toJson(snapshotX, writer);
                }
                File fileY = new File(HUD_OFFSET_Y_FILE_PATH);
                fileY.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(fileY)) {
                    GSON.toJson(snapshotY, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save HUD layout offsets asynchronously", e);
            }
        });
    }

    private synchronized void loadHudSettings() {
        try {
            File file = new File(HUD_SETTINGS_FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveHudSettings();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<ConcurrentHashMap<UUID, Boolean>>() {}.getType();
                Map<UUID, Boolean> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    hudSettings.clear();
                    hudSettings.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load hud configurations", e);
        }
    }

    private synchronized void saveHudSettings() {
        final Map<UUID, Boolean> snapshot = new HashMap<>(hudSettings);
        ioExecutor.submit(() -> {
            try {
                File file = new File(HUD_SETTINGS_FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save hud configurations asynchronously", e);
            }
        });
    }
}
