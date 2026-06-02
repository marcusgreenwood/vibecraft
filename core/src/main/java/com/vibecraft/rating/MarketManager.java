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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public class MarketManager {

    private static final String MARKET_FILE = "config/vibecraft_dynamic_market.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static MarketManager instance;

    public static synchronized MarketManager getInstance() {
        if (instance == null) {
            instance = new MarketManager();
        }
        return instance;
    }

    public static class MarketSettings {
        public int priceRecoveryIntervalMinutes = 2; // Recovery scheduler interval (minutes)
        public int priceRecoveryNoSaleThresholdMinutes = 2; // Minutes without sales before price rises
        public int floorPricePercent = 30; // Lower price bound (% of base)
        public int ceilingPricePercent = 150; // Upper price bound (% of base)
    }

    public static class MarketData {
        public int currentPrice;
        public int basePrice;
        public long lastTransactionTime;
        public int cumulativeSales;

        public MarketData() {}

        public MarketData(int basePrice) {
            this.currentPrice = basePrice;
            this.basePrice = basePrice;
            this.lastTransactionTime = System.currentTimeMillis();
            this.cumulativeSales = 0;
        }
    }

    public static class MarketStore {
        public MarketSettings marketSettings = new MarketSettings();
        public Map<String, MarketData> marketRegistry = new HashMap<>();
    }

    private MarketStore marketStore = new MarketStore();
    private final java.util.concurrent.ExecutorService ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> recoveryTaskFuture;
    private int activeIntervalMinutes = -1;

    private MarketManager() {
        loadMarketData();
    }

    public synchronized void loadMarketData() {
        try {
            File file = new File(MARKET_FILE);
            if (file.exists()) {
                try (FileReader reader = new FileReader(file)) {
                    Type type = new TypeToken<MarketStore>() {}.getType();
                    MarketStore loaded = GSON.fromJson(reader, type);
                    if (loaded != null) {
                        this.marketStore = loaded;
                        if (this.marketStore.marketSettings == null) {
                            this.marketStore.marketSettings = new MarketSettings();
                        }
                        if (this.marketStore.marketRegistry == null) {
                            this.marketStore.marketRegistry = new HashMap<>();
                        }
                    }
                }
            } else {
                saveMarketData();
            }

            // Restart scheduler after successful load
            setupScheduler();
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load dynamic market data", e);
            setupScheduler(); // Ensure scheduler starts even on exception
        }
    }

    public synchronized void saveMarketData() {
        final MarketStore snapshot = new MarketStore();
        snapshot.marketSettings = new MarketSettings();
        snapshot.marketSettings.priceRecoveryIntervalMinutes = marketStore.marketSettings.priceRecoveryIntervalMinutes;
        snapshot.marketSettings.priceRecoveryNoSaleThresholdMinutes = marketStore.marketSettings.priceRecoveryNoSaleThresholdMinutes;
        snapshot.marketSettings.floorPricePercent = marketStore.marketSettings.floorPricePercent;
        snapshot.marketSettings.ceilingPricePercent = marketStore.marketSettings.ceilingPricePercent;

        for (Map.Entry<String, MarketData> entry : marketStore.marketRegistry.entrySet()) {
            MarketData d = entry.getValue();
            MarketData copy = new MarketData();
            copy.currentPrice = d.currentPrice;
            copy.basePrice = d.basePrice;
            copy.lastTransactionTime = d.lastTransactionTime;
            copy.cumulativeSales = d.cumulativeSales;
            snapshot.marketRegistry.put(entry.getKey(), copy);
        }

        ioExecutor.submit(() -> {
            try {
                File file = new File(MARKET_FILE);
                file.getParentFile().mkdirs();
                try (FileWriter writer = new FileWriter(file)) {
                    GSON.toJson(snapshot, writer);
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to save dynamic market data asynchronously", e);
            }
        });
    }

    private synchronized void setupScheduler() {
        int targetInterval = marketStore.marketSettings.priceRecoveryIntervalMinutes;
        if (targetInterval <= 0) targetInterval = 2; // Minimum guard

        // Only reschedule if interval changed
        if (targetInterval != activeIntervalMinutes) {
            if (recoveryTaskFuture != null) {
                recoveryTaskFuture.cancel(true);
            }
            activeIntervalMinutes = targetInterval;
            recoveryTaskFuture = scheduler.scheduleAtFixedRate(
                this::tickPriceRecovery,
                activeIntervalMinutes,
                activeIntervalMinutes,
                TimeUnit.MINUTES
            );
            Vibecraft.LOGGER.info("Dynamic Market Recovery Scheduler re-scheduled with interval: " + activeIntervalMinutes + " minutes.");
        }
    }

    public synchronized int getCurrentPrice(String itemId, int basePrice) {
        MarketData data = marketStore.marketRegistry.computeIfAbsent(itemId, k -> new MarketData(basePrice));

        // Refresh basePrice to prevent drift
        if (data.basePrice <= 0) {
            data.basePrice = basePrice;
        }
        if (data.currentPrice <= 0) {
            data.currentPrice = basePrice;
        }
        return data.currentPrice;
    }

    public synchronized double getPriceChangeRate(String itemId, int basePrice) {
        int current = getCurrentPrice(itemId, basePrice);
        if (basePrice <= 0) return 0.0;
        return ((double) (current - basePrice) / basePrice) * 100.0;
    }

    /**
     * Registers a sale event — causes gradual price decrease due to oversupply.
     */
    public synchronized void registerSale(String itemId, int amount, int basePrice) {
        if (amount <= 0) return;
        MarketData data = marketStore.marketRegistry.computeIfAbsent(itemId, k -> new MarketData(basePrice));
        data.basePrice = basePrice;
        data.lastTransactionTime = System.currentTimeMillis();
        data.cumulativeSales += amount;
        saveMarketData();
    }

    /**
     * Registers a purchase event — causes gradual price increase due to demand.
     */
    public synchronized void registerPurchase(String itemId, int amount, int basePrice) {
        if (amount <= 0) return;
        MarketData data = marketStore.marketRegistry.computeIfAbsent(itemId, k -> new MarketData(basePrice));
        data.basePrice = basePrice;
        data.lastTransactionTime = System.currentTimeMillis();
        saveMarketData();
    }

    /**
     * Periodic price recovery tick — randomly adjusts prices within floor/ceiling bounds.
     */
    private synchronized void tickPriceRecovery() {
        boolean changed = false;
        java.util.Random random = new java.util.Random();

        int floorPercent = marketStore.marketSettings.floorPricePercent;
        if (floorPercent <= 0) floorPercent = 30;

        int ceilingPercent = marketStore.marketSettings.ceilingPricePercent;
        if (ceilingPercent <= 0) ceilingPercent = 150;

        for (Map.Entry<String, MarketData> entry : marketStore.marketRegistry.entrySet()) {
            MarketData data = entry.getValue();
            if (data.basePrice <= 0) continue;

            int minPrice = (int) (data.basePrice * (floorPercent / 100.0));
            int maxPrice = (int) (data.basePrice * (ceilingPercent / 100.0));

            // Random 1%-5% price change
            double changePercent = 0.01 + random.nextDouble() * 0.04;
            int changeAmount = (int) (data.basePrice * changePercent);
            if (changeAmount < 1) {
                changeAmount = 1;
            }

            if (random.nextBoolean()) {
                // Price rise
                data.currentPrice = Math.min(maxPrice, data.currentPrice + changeAmount);
            } else {
                // Price drop
                data.currentPrice = Math.max(minPrice, data.currentPrice - changeAmount);
            }
            changed = true;
        }

        if (changed) {
            saveMarketData();
        }
    }
}
