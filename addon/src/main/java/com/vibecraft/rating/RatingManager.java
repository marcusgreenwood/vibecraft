package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.vibecraft.Vibecraft;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RatingManager {

    private static final String FILE_PATH = "config/cobblepack_ratings.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static RatingManager instance;

    private final Map<UUID, PlayerRating> ratings = new ConcurrentHashMap<>();
    private final java.util.concurrent.ExecutorService ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();

    private RatingManager() {
        loadData();
    }

    public static synchronized RatingManager getInstance() {
        if (instance == null) {
            instance = new RatingManager();
        }
        return instance;
    }

    public static class MatchRecord {
        private String opponentName;
        private boolean victory;
        private int eloChange;
        private long timestamp;

        public MatchRecord() {}

        public MatchRecord(String opponentName, boolean victory, int eloChange, long timestamp) {
            this.opponentName = opponentName;
            this.victory = victory;
            this.eloChange = eloChange;
            this.timestamp = timestamp;
        }

        public String getOpponentName() { return opponentName; }
        public boolean isVictory() { return victory; }
        public int getEloChange() { return eloChange; }
        public long getTimestamp() { return timestamp; }
    }

    public static class PlayerRating {
        private int elo = 1000;
        private int wins = 0;
        private int losses = 0;
        private java.util.List<MatchRecord> history = new java.util.ArrayList<>();

        public PlayerRating() {}

        public PlayerRating(int elo, int wins, int losses) {
            this.elo = elo;
            this.wins = wins;
            this.losses = losses;
        }

        public int getElo() { return elo; }
        public int getWins() { return wins; }
        public int getLosses() { return losses; }
        public java.util.List<MatchRecord> getHistory() {
            if (history == null) {
                history = new java.util.ArrayList<>();
            }
            return history;
        }

        public void setElo(int elo) { this.elo = elo; }
        public void incrementWins() { this.wins++; }
        public void incrementLosses() { this.losses++; }

        public void addMatchRecord(String opponentName, boolean victory, int eloChange) {
            getHistory();
            if (history.size() >= 5) {
                history.remove(0);
            }
            history.add(new MatchRecord(opponentName, victory, eloChange, System.currentTimeMillis()));
        }
    }

    public PlayerRating getOrCreateRating(UUID uuid) {
        return ratings.computeIfAbsent(uuid, k -> new PlayerRating());
    }

    public int getElo(UUID uuid) {
        return getOrCreateRating(uuid).getElo();
    }

    public synchronized void updateRatings(UUID winnerUuid, UUID loserUuid, String winnerName, String loserName) {
        PlayerRating winner = getOrCreateRating(winnerUuid);
        PlayerRating loser = getOrCreateRating(loserUuid);

        int rA = winner.getElo();
        int rB = loser.getElo();

        // Standard ELO Matchmaking Mathematics
        double expectedWinner = 1.0 / (1.0 + Math.pow(10.0, (rB - rA) / 400.0));
        double expectedLoser = 1.0 / (1.0 + Math.pow(10.0, (rA - rB) / 400.0));

        int kFactor = 32;

        int winnerChange = (int) Math.round(kFactor * (1.0 - expectedWinner));
        int loserChange = (int) Math.round(kFactor * (0.0 - expectedLoser));

        // Prevent ELO floor abuse: if loser is already at or below floor (100), no ELO changes should occur.
        if (rB <= 100) {
            winnerChange = 0;
            loserChange = 0;
        }

        // Enforce safety limits (minimum ELO is 100)
        winner.setElo(Math.max(100, rA + winnerChange));
        loser.setElo(Math.max(100, rB + loserChange));

        winner.incrementWins();
        loser.incrementLosses();

        // Log recent match logs!
        winner.addMatchRecord(loserName, true, winnerChange);
        loser.addMatchRecord(winnerName, false, loserChange);

        Vibecraft.LOGGER.info("ELO Updated! Winner: {} (+{}), Loser: {} ({})", winnerUuid, winnerChange, loserUuid, loserChange);
        saveData();
    }

    public Map<UUID, PlayerRating> getAllRatings() {
        return new HashMap<>(ratings);
    }

    private synchronized void loadData() {
        try {
            File file = new File(FILE_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveData();
                return;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<ConcurrentHashMap<UUID, PlayerRating>>() {}.getType();
                Map<UUID, PlayerRating> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    ratings.clear();
                    ratings.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load rating data", e);
        }
    }

    public synchronized void saveData() {
        final Map<UUID, PlayerRating> snapshot = new HashMap<>();
        for (Map.Entry<UUID, PlayerRating> entry : ratings.entrySet()) {
            PlayerRating r = entry.getValue();
            PlayerRating copy = new PlayerRating(r.getElo(), r.getWins(), r.getLosses());
            copy.getHistory().addAll(r.getHistory());
            snapshot.put(entry.getKey(), copy);
        }
        ioExecutor.submit(() -> {
            try {
                File file = new File(FILE_PATH);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save rating data asynchronously", e);
            }
        });
    }
}
