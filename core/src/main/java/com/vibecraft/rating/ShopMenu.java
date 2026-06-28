package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.vibecraft.Vibecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ShopMenu {

    private static final String CONFIG_PATH = "config/vibecraft_shops_config.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class ShopItem {
        public int slot;
        public String itemId;
        public String fallbackItemId;
        public int unitCount;
        public int basePrice;
        public String displayName;
        public String description;
        public String nbt; // SNBT data for precise item NBT capture

        public ShopItem() {}

        public ShopItem(int slot, String itemId, String fallbackItemId, int unitCount, int basePrice, String displayName, String description, String nbt) {
            this.slot = slot;
            this.itemId = itemId;
            this.fallbackItemId = fallbackItemId;
            this.unitCount = unitCount;
            this.basePrice = basePrice;
            this.displayName = displayName;
            this.description = description;
            this.nbt = nbt;
        }
    }

    private static Map<String, List<ShopItem>> shopsConfig = new HashMap<>();
    private static final Map<net.minecraft.world.item.Item, Integer> SELL_PRICES = new HashMap<>();

    static {
        loadConfig();
    }

    public static synchronized void loadConfig() {
        reloadConfigWithResult();
    }

    public static synchronized boolean reloadConfigWithResult() {
        try {
            File file = new File(CONFIG_PATH);
            if (!file.exists()) {
                file.getParentFile().mkdirs();
                saveDefaultConfig();
                return true;
            }
            try (FileReader reader = new FileReader(file)) {
                Type type = new TypeToken<Map<String, List<ShopItem>>>() {}.getType();
                Map<String, List<ShopItem>> loaded = GSON.fromJson(reader, type);
                if (loaded != null) {
                    shopsConfig.clear();
                    shopsConfig.putAll(loaded);

                    // Populate SELL_PRICES dynamically from any shop lists (backward compatibility & global dynamic markets)
                    SELL_PRICES.clear();
                    for (Map.Entry<String, List<ShopItem>> entry : shopsConfig.entrySet()) {
                        for (ShopItem item : entry.getValue()) {
                            try {
                                net.minecraft.world.item.Item mcItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(item.itemId));
                                if (mcItem != null && mcItem != Items.AIR) {
                                    SELL_PRICES.put(mcItem, item.basePrice);
                                }
                            } catch (Exception e) {
                                // ignore
                            }
                        }
                    }

                    MarketManager.getInstance().loadMarketData();
                    return true;
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to load/reload shops configuration", e);
        }
        return false;
    }

    public static synchronized void saveDefaultConfig() {
        try {
            shopsConfig.clear();

            // Default BUY shop
            List<ShopItem> buyList = new ArrayList<>();
            buyList.add(new ShopItem(10, "minecraft:bread", "minecraft:bread", 5, 50, "Bread x5", "Tasty bread to restore hunger.", null));
            buyList.add(new ShopItem(11, "minecraft:cooked_beef", "minecraft:cooked_beef", 5, 100, "Cooked Beef x5", "Fills you up nicely.", null));
            buyList.add(new ShopItem(12, "minecraft:iron_ingot", "minecraft:iron_ingot", 1, 150, "Iron Ingot x1", "Basic ingot for crafting equipment.", null));
            buyList.add(new ShopItem(13, "minecraft:gold_ingot", "minecraft:gold_ingot", 1, 300, "Gold Ingot x1", "Shiny and useful gold ingot.", null));
            buyList.add(new ShopItem(14, "minecraft:diamond", "minecraft:diamond", 1, 1500, "Diamond x1", "Rare and powerful diamond.", null));
            buyList.add(new ShopItem(15, "minecraft:golden_apple", "minecraft:golden_apple", 1, 1000, "Golden Apple x1", "Magical apple with healing properties.", null));
            buyList.add(new ShopItem(16, "minecraft:experience_bottle", "minecraft:experience_bottle", 5, 500, "XP Bottle x5", "Smash for a burst of experience.", null));
            buyList.add(new ShopItem(17, "minecraft:paper", "minecraft:paper", 1, 5000, "Land Deed x1", "Claim a chunk outside spawn. Right-click to use.", null));
            buyList.add(new ShopItem(45, "minecraft:netherite_upgrade_smithing_template", "minecraft:netherite_upgrade_smithing_template", 1, 8000, "Netherite Upgrade Template x1", "Required to upgrade gear to netherite.", null));
            shopsConfig.put("[ Default Buy Shop ]", buyList);

            // Default SELL shop
            List<ShopItem> sellList = new ArrayList<>();
            sellList.add(new ShopItem(10, "minecraft:coal", "minecraft:coal", 1, 10, "Coal x1 (sell)", "Sell coal for 10 gold each.", null));
            sellList.add(new ShopItem(11, "minecraft:raw_iron", "minecraft:raw_iron", 1, 40, "Raw Iron x1 (sell)", "Sell raw iron for 40 gold each.", null));
            sellList.add(new ShopItem(12, "minecraft:iron_ingot", "minecraft:iron_ingot", 1, 50, "Iron Ingot x1 (sell)", "Sell iron ingots for 50 gold each.", null));
            sellList.add(new ShopItem(13, "minecraft:raw_gold", "minecraft:raw_gold", 1, 120, "Raw Gold x1 (sell)", "Sell raw gold for 120 gold each.", null));
            sellList.add(new ShopItem(14, "minecraft:gold_ingot", "minecraft:gold_ingot", 1, 150, "Gold Ingot x1 (sell)", "Sell gold ingots for 150 gold each.", null));
            sellList.add(new ShopItem(15, "minecraft:diamond", "minecraft:diamond", 1, 800, "Diamond x1 (sell)", "Sell diamonds for 800 gold each.", null));
            sellList.add(new ShopItem(16, "minecraft:netherite_ingot", "minecraft:netherite_ingot", 1, 5000, "Netherite Ingot x1 (sell)", "Sell netherite ingots for 5,000 gold each.", null));
            sellList.add(new ShopItem(17, "minecraft:wheat", "minecraft:wheat", 1, 8, "Wheat x1 (sell)", "Sell wheat for 8 gold each.", null));
            sellList.add(new ShopItem(18, "minecraft:potato", "minecraft:potato", 1, 5, "Potato x1 (sell)", "Sell potatoes for 5 gold each.", null));
            sellList.add(new ShopItem(19, "minecraft:carrot", "minecraft:carrot", 1, 5, "Carrot x1 (sell)", "Sell carrots for 5 gold each.", null));
            sellList.add(new ShopItem(20, "minecraft:apple", "minecraft:apple", 1, 12, "Apple x1 (sell)", "Sell apples for 12 gold each.", null));
            sellList.add(new ShopItem(21, "minecraft:pumpkin", "minecraft:pumpkin", 1, 15, "Pumpkin x1 (sell)", "Sell pumpkins for 15 gold each.", null));
            sellList.add(new ShopItem(22, "minecraft:beetroot", "minecraft:beetroot", 1, 6, "Beetroot x1 (sell)", "Sell beetroot for 6 gold each.", null));
            sellList.add(new ShopItem(45, "minecraft:netherite_block", "minecraft:netherite_block", 1, 45000, "Netherite Block x1 (sell)", "Sell netherite blocks for 45,000 gold each.", null));
            shopsConfig.put("[ Default Sell Shop ]", sellList);

            // Populate initial SELL_PRICES
            SELL_PRICES.clear();
            for (ShopItem item : sellList) {
                try {
                    net.minecraft.world.item.Item mcItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(item.itemId));
                    if (mcItem != null && mcItem != Items.AIR) {
                        SELL_PRICES.put(mcItem, item.basePrice);
                    }
                } catch (Exception e) {
                    Vibecraft.LOGGER.error("Failed to parse sell item from config: " + item.itemId, e);
                }
            }

            File file = new File(CONFIG_PATH);
            file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(shopsConfig, writer);
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to save default shops configuration", e);
        }
    }

    public static synchronized void reloadConfig() {
        loadConfig();
    }

    public static List<ShopItem> getShopItems(String shopName) {
        if (shopName == null) return new ArrayList<>();
        return shopsConfig.getOrDefault(shopName, new ArrayList<>());
    }

    public static void open(ServerPlayer player, String shopType) {
        open(player, shopType, null);
    }

    public static void open(ServerPlayer player, String shopType, String customTitle) {
        if (customTitle == null || customTitle.isEmpty()) {
            customTitle = (shopType.toLowerCase().contains("sell")) ? "[ Default Sell Shop ]" : "[ Default Buy Shop ]";
        }
        String typeLower = shopType.toLowerCase();
        if (typeLower.contains("sell")) {
            openSellShop(player, customTitle, typeLower);
        } else {
            openBuyShop(player, customTitle, typeLower);
        }
    }

    public static void openBuyShop(ServerPlayer player, String npcName, String shopType) {
        SimpleContainer inv = new SimpleContainer(54); // 9x6 GUI
        String menuTitle = npcName.replace('&', '§');
        player.openMenu(new SimpleMenuProvider(
            (syncId, playerInv, p) -> {
                BuyShopScreenHandler handler = new BuyShopScreenHandler(syncId, playerInv, inv, player, npcName, shopType);
                handler.populatePage(0);
                return handler;
            },
            Component.literal(menuTitle)
        ));
    }

    public static class BuyShopScreenHandler extends ChestMenu {
        private final ServerPlayer player;
        private final SimpleContainer inventory;
        private final String npcName;
        private final String shopType;
        private int currentPage = 0;

        public BuyShopScreenHandler(int syncId, Inventory playerInventory, SimpleContainer inventory, ServerPlayer player, String npcName, String shopType) {
            super(MenuType.GENERIC_9x6, syncId, playerInventory, inventory, 6);
            this.player = player;
            this.inventory = inventory;
            this.npcName = npcName;
            this.shopType = shopType;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        public void populatePage(int page) {
            this.currentPage = page;

            // 1. Clear background panes (slots 0 to 53, except slot 49, 48, 50)
            ItemStack bg = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
            bg.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
            for (int i = 0; i < 54; i++) {
                if (i != 49 && i != 48 && i != 50) {
                    this.inventory.setItem(i, bg.copy());
                }
            }

            // 2. Populate shop items for this page
            List<ShopItem> allItems = getShopItems(this.npcName);
            for (ShopItem shopItem : allItems) {
                int itemPage = shopItem.slot / 45;
                int relativeSlot = shopItem.slot % 45;
                if (itemPage == page) {
                    ItemStack stack = createItemStack(shopItem, player.registryAccess());

                    int currentPrice = MarketManager.getInstance().getCurrentPrice(shopItem.itemId, shopItem.basePrice);

                    List<Component> lore = new ArrayList<>();
                    net.minecraft.world.item.component.ItemLore origLore = stack.get(DataComponents.LORE);
                    if (origLore != null) {
                        lore.addAll(origLore.lines());
                    }
                    lore.add(Component.literal(""));
                    lore.add(Component.literal(" Desc: " + shopItem.description).withStyle(ChatFormatting.GRAY));
                    lore.add(Component.literal(" Qty: ").withStyle(ChatFormatting.GRAY).append(Component.literal(shopItem.unitCount + "").withStyle(ChatFormatting.WHITE)));
                    lore.add(Component.literal(" Current Price: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.format("%,d Gold", currentPrice)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
                    lore.add(Component.literal(""));
                    lore.add(Component.literal("=== Purchase Controls ===").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));

                    int q1 = shopItem.unitCount * 1;
                    int p1 = currentPrice * 1;
                    lore.add(Component.literal(" [Left-Click] Buy x1 (" + q1 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p1)).withStyle(ChatFormatting.YELLOW)));

                    int q5 = shopItem.unitCount * 5;
                    int p5 = currentPrice * 5;
                    lore.add(Component.literal(" [Right-Click] Buy x5 (" + q5 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p5)).withStyle(ChatFormatting.YELLOW)));

                    int q10 = shopItem.unitCount * 10;
                    int p10 = currentPrice * 10;
                    lore.add(Component.literal(" [Shift+Left] Buy x10 (" + q10 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p10)).withStyle(ChatFormatting.YELLOW)));

                    int q64 = shopItem.unitCount * 64;
                    int p64 = currentPrice * 64;
                    lore.add(Component.literal(" [Shift+Right] Buy x64 (" + q64 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p64)).withStyle(ChatFormatting.YELLOW)));

                    lore.add(Component.literal("==============================").withStyle(ChatFormatting.DARK_PURPLE));

                    stack.set(DataComponents.LORE, new ItemLore(lore));
                    this.inventory.setItem(relativeSlot, stack);
                }
            }

            // 3. Render asset status at slot 49
            refreshBalanceSlotOnly();

            // 4. Render previous page at slot 48
            if (page > 0) {
                ItemStack prev = new ItemStack(Items.ARROW);
                prev.set(DataComponents.CUSTOM_NAME, Component.literal("< Previous Page").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                List<Component> prevLore = List.of(
                    Component.literal(""),
                    Component.literal("Click to go to the previous shop page.").withStyle(ChatFormatting.GRAY)
                );
                prev.set(DataComponents.LORE, new ItemLore(prevLore));
                this.inventory.setItem(48, prev);
            } else {
                ItemStack prev = new ItemStack(Items.FEATHER);
                prev.set(DataComponents.CUSTOM_NAME, Component.literal("< No Previous Page").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                List<Component> prevLore = List.of(
                    Component.literal(""),
                    Component.literal("This is the first page.").withStyle(ChatFormatting.GRAY)
                );
                prev.set(DataComponents.LORE, new ItemLore(prevLore));
                this.inventory.setItem(48, prev);
            }

            // 5. Render next page at slot 50
            boolean hasNextPage = false;
            for (ShopItem shopItem : allItems) {
                if (shopItem.slot / 45 > page) {
                    hasNextPage = true;
                    break;
                }
            }

            if (hasNextPage) {
                ItemStack next = new ItemStack(Items.ARROW);
                next.set(DataComponents.CUSTOM_NAME, Component.literal("Next Page >").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                List<Component> nextLore = List.of(
                    Component.literal(""),
                    Component.literal("Click to go to the next shop page.").withStyle(ChatFormatting.GRAY)
                );
                next.set(DataComponents.LORE, new ItemLore(nextLore));
                this.inventory.setItem(50, next);
            } else {
                ItemStack next = new ItemStack(Items.FEATHER);
                next.set(DataComponents.CUSTOM_NAME, Component.literal("No Next Page >").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                List<Component> nextLore = List.of(
                    Component.literal(""),
                    Component.literal("This is the last page.").withStyle(ChatFormatting.GRAY)
                );
                next.set(DataComponents.LORE, new ItemLore(nextLore));
                this.inventory.setItem(50, next);
            }

            this.sendAllDataToRemote();
        }

        public void refreshBalanceSlotOnly() {
            int balance = EconomyManager.getInstance().getBalance(player.getUUID());
            ItemStack balanceItem = new ItemStack(Items.SUNFLOWER);
            balanceItem.set(DataComponents.CUSTOM_NAME, Component.literal("My Assets").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            List<Component> balanceLore = List.of(
                Component.literal(""),
                Component.literal("Player: " + player.getName().getString()).withStyle(ChatFormatting.WHITE),
                Component.literal("Balance: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(String.format("%,d Gold", balance)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)),
                Component.literal("")
            );
            balanceItem.set(DataComponents.LORE, new ItemLore(balanceLore));
            this.inventory.setItem(49, balanceItem);
        }

        public void refreshBalanceSlot() {
            refreshBalanceSlotOnly();
            this.sendAllDataToRemote();
        }

        @Override
        public void clicked(int slotIndex, int button, ClickType actionType, Player playerEntity) {
            if (slotIndex == 48) {
                if (currentPage > 0) {
                    player.getServer().execute(() -> populatePage(currentPage - 1));
                } else {
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                sendAllDataToRemote();
                return;
            }
            if (slotIndex == 50) {
                List<ShopItem> allItems = getShopItems(this.npcName);
                boolean hasNextPage = false;
                for (ShopItem shopItem : allItems) {
                    if (shopItem.slot / 45 > currentPage) {
                        hasNextPage = true;
                        break;
                    }
                }
                if (hasNextPage) {
                    player.getServer().execute(() -> populatePage(currentPage + 1));
                } else {
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                sendAllDataToRemote();
                return;
            }

            if (slotIndex >= 0 && slotIndex < 45) {
                List<ShopItem> items = getShopItems(this.npcName);
                ShopItem clickedItem = null;
                for (ShopItem item : items) {
                    int itemPage = item.slot / 45;
                    int relativeSlot = item.slot % 45;
                    if (itemPage == currentPage && relativeSlot == slotIndex) {
                        clickedItem = item;
                        break;
                    }
                }

                if (clickedItem != null) {
                    int multiplier = 1;
                    String clickTypeStr = "left-click";

                    if (actionType == ClickType.PICKUP) {
                        if (button == 0) {
                            multiplier = 1;
                            clickTypeStr = "left-click";
                        } else if (button == 1) {
                            multiplier = 5;
                            clickTypeStr = "right-click";
                        }
                    } else if (actionType == ClickType.QUICK_MOVE) {
                        if (button == 0) {
                            multiplier = 10;
                            clickTypeStr = "shift+left";
                        } else if (button == 1) {
                            multiplier = 64;
                            clickTypeStr = "shift+right";
                        }
                    } else {
                        sendAllDataToRemote();
                        return;
                    }

                    final ShopItem finalItem = clickedItem;
                    final int finalMultiplier = multiplier;
                    final String finalClickType = clickTypeStr;

                    player.getServer().execute(() -> {
                        processPurchase(player, finalItem, finalMultiplier, finalClickType);
                        refreshBalanceSlot();
                    });
                }
            }
            sendAllDataToRemote();
        }
    }

    public static void openSellShop(ServerPlayer player, String npcName, String shopType) {
        SimpleContainer inv = new SimpleContainer(54); // 9x6 GUI
        String menuTitle = npcName.replace('&', '§');
        player.openMenu(new SimpleMenuProvider(
            (syncId, playerInv, p) -> {
                SellShopScreenHandler handler = new SellShopScreenHandler(syncId, playerInv, inv, player, npcName, shopType);
                handler.populatePage(0);
                return handler;
            },
            Component.literal(menuTitle)
        ));
    }

    public static class SellShopScreenHandler extends ChestMenu {
        private final ServerPlayer player;
        private final SimpleContainer inventory;
        private final String npcName;
        private final String shopType;
        private int currentPage = 0;

        public SellShopScreenHandler(int syncId, Inventory playerInventory, SimpleContainer inventory, ServerPlayer player, String npcName, String shopType) {
            super(MenuType.GENERIC_9x6, syncId, playerInventory, inventory, 6);
            this.player = player;
            this.inventory = inventory;
            this.npcName = npcName;
            this.shopType = shopType;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        public void populatePage(int page) {
            this.currentPage = page;

            // 1. Clear background panes (slots 0 to 53, except slot 49, 48, 50)
            ItemStack bg = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
            bg.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
            for (int i = 0; i < 54; i++) {
                if (i != 49 && i != 48 && i != 50) {
                    this.inventory.setItem(i, bg.copy());
                }
            }

            // 2. Populate shop items for this page
            List<ShopItem> allItems = getShopItems(this.npcName);
            for (ShopItem shopItem : allItems) {
                int itemPage = shopItem.slot / 45;
                int relativeSlot = shopItem.slot % 45;
                if (itemPage == page) {
                    ItemStack stack = createItemStack(shopItem, player.registryAccess());

                    int currentPrice = MarketManager.getInstance().getCurrentPrice(shopItem.itemId, shopItem.basePrice);
                    int sellPrice = (int) (currentPrice * 0.7);
                    if (sellPrice < 1) sellPrice = 1;
                    double changeRate = MarketManager.getInstance().getPriceChangeRate(shopItem.itemId, shopItem.basePrice);

                    Component trendText;
                    if (changeRate > 0.0) {
                        trendText = Component.literal(String.format("+%.1f%% Rising", changeRate)).withStyle(ChatFormatting.RED);
                    } else if (changeRate < 0.0) {
                        trendText = Component.literal(String.format("-%.1f%% Falling", Math.abs(changeRate))).withStyle(ChatFormatting.AQUA);
                    } else {
                        trendText = Component.literal("No Change").withStyle(ChatFormatting.GRAY);
                    }

                    List<Component> lore = new ArrayList<>();
                    net.minecraft.world.item.component.ItemLore origLore = stack.get(DataComponents.LORE);
                    if (origLore != null) {
                        lore.addAll(origLore.lines());
                    }
                    lore.add(Component.literal(""));
                    lore.add(Component.literal(" Desc: " + shopItem.description).withStyle(ChatFormatting.GRAY));
                    lore.add(Component.literal(" Unit: ").withStyle(ChatFormatting.GRAY).append(Component.literal(shopItem.unitCount + "").withStyle(ChatFormatting.WHITE)));
                    lore.add(Component.literal(" Base Price: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.format("%,d Gold", shopItem.basePrice)).withStyle(ChatFormatting.WHITE)));
                    lore.add(Component.literal(" Current Market: ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", currentPrice)).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(" [").withStyle(ChatFormatting.GRAY))
                        .append(trendText)
                        .append(Component.literal("]").withStyle(ChatFormatting.GRAY)));
                    lore.add(Component.literal(" Sell Price: ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", sellPrice)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
                    lore.add(Component.literal(""));
                    lore.add(Component.literal("=== Sell Controls ===").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD));

                    int q1 = shopItem.unitCount * 1;
                    int p1 = sellPrice * 1;
                    lore.add(Component.literal(" [Left-Click] Sell x1 (" + q1 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p1)).withStyle(ChatFormatting.YELLOW)));

                    int q5 = shopItem.unitCount * 5;
                    int p5 = sellPrice * 5;
                    lore.add(Component.literal(" [Right-Click] Sell x5 (" + q5 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p5)).withStyle(ChatFormatting.YELLOW)));

                    int q10 = shopItem.unitCount * 10;
                    int p10 = sellPrice * 10;
                    lore.add(Component.literal(" [Shift+Left] Sell x10 (" + q10 + " items): ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(String.format("%,d Gold", p10)).withStyle(ChatFormatting.YELLOW)));

                    lore.add(Component.literal(" [Shift+Right] Sell All (bulk sell from inventory)").withStyle(ChatFormatting.AQUA));
                    lore.add(Component.literal("==============================").withStyle(ChatFormatting.DARK_GREEN));

                    stack.set(DataComponents.LORE, new ItemLore(lore));
                    this.inventory.setItem(relativeSlot, stack);
                }
            }

            // 3. Render asset status at slot 49
            refreshBalanceSlotOnly();

            // 4. Render previous page at slot 48
            if (page > 0) {
                ItemStack prev = new ItemStack(Items.ARROW);
                prev.set(DataComponents.CUSTOM_NAME, Component.literal("< Previous Page").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                List<Component> prevLore = List.of(
                    Component.literal(""),
                    Component.literal("Click to go to the previous shop page.").withStyle(ChatFormatting.GRAY)
                );
                prev.set(DataComponents.LORE, new ItemLore(prevLore));
                this.inventory.setItem(48, prev);
            } else {
                ItemStack prev = new ItemStack(Items.FEATHER);
                prev.set(DataComponents.CUSTOM_NAME, Component.literal("< No Previous Page").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                List<Component> prevLore = List.of(
                    Component.literal(""),
                    Component.literal("This is the first page.").withStyle(ChatFormatting.GRAY)
                );
                prev.set(DataComponents.LORE, new ItemLore(prevLore));
                this.inventory.setItem(48, prev);
            }

            // 5. Render next page at slot 50
            boolean hasNextPage = false;
            for (ShopItem shopItem : allItems) {
                if (shopItem.slot / 45 > page) {
                    hasNextPage = true;
                    break;
                }
            }

            if (hasNextPage) {
                ItemStack next = new ItemStack(Items.ARROW);
                next.set(DataComponents.CUSTOM_NAME, Component.literal("Next Page >").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                List<Component> nextLore = List.of(
                    Component.literal(""),
                    Component.literal("Click to go to the next shop page.").withStyle(ChatFormatting.GRAY)
                );
                next.set(DataComponents.LORE, new ItemLore(nextLore));
                this.inventory.setItem(50, next);
            } else {
                ItemStack next = new ItemStack(Items.FEATHER);
                next.set(DataComponents.CUSTOM_NAME, Component.literal("No Next Page >").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                List<Component> nextLore = List.of(
                    Component.literal(""),
                    Component.literal("This is the last page.").withStyle(ChatFormatting.GRAY)
                );
                next.set(DataComponents.LORE, new ItemLore(nextLore));
                this.inventory.setItem(50, next);
            }

            this.sendAllDataToRemote();
        }

        public void refreshBalanceSlotOnly() {
            int balance = EconomyManager.getInstance().getBalance(player.getUUID());
            ItemStack balanceItem = new ItemStack(Items.SUNFLOWER);
            balanceItem.set(DataComponents.CUSTOM_NAME, Component.literal("My Assets").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            List<Component> balanceLore = List.of(
                Component.literal(""),
                Component.literal("Player: " + player.getName().getString()).withStyle(ChatFormatting.WHITE),
                Component.literal("Balance: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(String.format("%,d Gold", balance)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)),
                Component.literal("")
            );
            balanceItem.set(DataComponents.LORE, new ItemLore(balanceLore));
            this.inventory.setItem(49, balanceItem);
        }

        public void refreshBalanceSlot() {
            refreshBalanceSlotOnly();
            this.sendAllDataToRemote();
        }

        public void refreshShopItems() {
            populatePage(currentPage);
        }

        @Override
        public void clicked(int slotIndex, int button, ClickType actionType, Player playerEntity) {
            if (slotIndex == 48) {
                if (currentPage > 0) {
                    player.getServer().execute(() -> populatePage(currentPage - 1));
                } else {
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                sendAllDataToRemote();
                return;
            }
            if (slotIndex == 50) {
                List<ShopItem> allItems = getShopItems(this.npcName);
                boolean hasNextPage = false;
                for (ShopItem shopItem : allItems) {
                    if (shopItem.slot / 45 > currentPage) {
                        hasNextPage = true;
                        break;
                    }
                }
                if (hasNextPage) {
                    player.getServer().execute(() -> populatePage(currentPage + 1));
                } else {
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                sendAllDataToRemote();
                return;
            }

            if (slotIndex >= 0 && slotIndex < 45) {
                List<ShopItem> items = getShopItems(this.npcName);
                ShopItem clickedItem = null;
                for (ShopItem item : items) {
                    int itemPage = item.slot / 45;
                    int relativeSlot = item.slot % 45;
                    if (itemPage == currentPage && relativeSlot == slotIndex) {
                        clickedItem = item;
                        break;
                    }
                }

                if (clickedItem != null) {
                    int multiplier = 1;
                    String clickTypeStr = "left-click";

                    if (actionType == ClickType.PICKUP) {
                        if (button == 0) {
                            multiplier = 1;
                            clickTypeStr = "left-click";
                        } else if (button == 1) {
                            multiplier = 5;
                            clickTypeStr = "right-click";
                        }
                    } else if (actionType == ClickType.QUICK_MOVE) {
                        if (button == 0) {
                            multiplier = 10;
                            clickTypeStr = "shift+left";
                        } else if (button == 1) {
                            multiplier = -1; // Bulk sell
                            clickTypeStr = "shift+right";
                        }
                    } else {
                        sendAllDataToRemote();
                        return;
                    }

                    final ShopItem finalItem = clickedItem;
                    final int finalMultiplier = multiplier;
                    final String finalClickType = clickTypeStr;

                    player.getServer().execute(() -> {
                        processInstantSell(player, finalItem, finalMultiplier, finalClickType);
                        refreshBalanceSlot();
                        refreshShopItems(); // Refresh live prices on UI!
                    });
                }
            }
            sendAllDataToRemote();
        }
    }

    public static ItemStack createItemStack(ShopItem shopItem, net.minecraft.core.HolderLookup.Provider registries) {
        if (shopItem.nbt != null && !shopItem.nbt.isEmpty()) {
            try {
                net.minecraft.nbt.CompoundTag nbt = net.minecraft.nbt.TagParser.parseTag(shopItem.nbt);
                java.util.Optional<ItemStack> opt = ItemStack.parse(registries, nbt);
                if (opt.isPresent()) {
                    ItemStack stack = opt.get();
                    stack.setCount(shopItem.unitCount);
                    return stack;
                }
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to parse shop item NBT: " + shopItem.nbt, e);
            }
        }
        ItemStack stack = resolveItem(shopItem.itemId, shopItem.fallbackItemId, shopItem.unitCount);
        if (shopItem.displayName != null && !shopItem.displayName.isEmpty()) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(shopItem.displayName));
        }
        return stack;
    }

    private static ItemStack resolveItem(String itemId, String fallbackItemId, int count) {
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
        if (item == null || item == Items.AIR) {
            item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(fallbackItemId));
        }
        if (item == null || item == Items.AIR) {
            item = Items.COOKIE;
        }
        return new ItemStack(item, count);
    }

    private static void processPurchase(ServerPlayer player, ShopItem shopItem, int multiplier, String clickType) {
        int currentPrice = MarketManager.getInstance().getCurrentPrice(shopItem.itemId, shopItem.basePrice);
        int totalQty = shopItem.unitCount * multiplier;
        int totalPrice = currentPrice * multiplier;

        int balance = EconomyManager.getInstance().getBalance(player.getUUID());

        if (balance < totalPrice) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);

            player.sendSystemMessage(Component.literal("[Purchase Failed] Insufficient balance!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            player.sendSystemMessage(Component.literal("   Item: " + shopItem.displayName + " (" + totalQty + " items)").withStyle(ChatFormatting.GRAY));
            player.sendSystemMessage(Component.literal("   Required: " + String.format("%,d Gold", totalPrice) + " / Balance: " + String.format("%,d Gold", balance)).withStyle(ChatFormatting.GRAY));
            return;
        }

        EconomyManager.getInstance().subtractBalance(player.getUUID(), totalPrice);

        // Register purchase in MarketManager to cause price appreciation!
        MarketManager.getInstance().registerPurchase(shopItem.itemId, totalQty, shopItem.basePrice);

        ItemStack stack = createItemStack(shopItem, player.registryAccess());

        if ((shopItem.nbt == null || shopItem.nbt.isEmpty()) && shopItem.itemId.equals("minecraft:paper") && shopItem.displayName != null && shopItem.displayName.contains("Deed")) {
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Land Deed").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            List<Component> loreList = List.of(
                Component.literal(""),
                Component.literal("Claim a chunk outside the spawn zone.").withStyle(ChatFormatting.GRAY),
                Component.literal("Cannot purchase within the central spawn protection zone.").withStyle(ChatFormatting.GRAY),
                Component.literal("Right-click while standing on the chunk to claim it.").withStyle(ChatFormatting.YELLOW)
            );
            stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(loreList));

            net.minecraft.nbt.CompoundTag nbtTag = new net.minecraft.nbt.CompoundTag();
            nbtTag.putBoolean("isLandDeed", true);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(nbtTag));
        }

        // Safe split stacks to prevent nether protocol / DecoderException packet overflows (>64)
        int maxStack = stack.getMaxStackSize();
        if (maxStack <= 0) maxStack = 64;

        int remainingQty = totalQty;
        while (remainingQty > 0) {
            int currentQty = Math.min(remainingQty, maxStack);
            ItemStack splitStack = stack.copy();
            splitStack.setCount(currentQty);

            if (!player.getInventory().add(splitStack)) {
                player.drop(splitStack, false);
                player.sendSystemMessage(Component.literal("Inventory full — purchased items dropped on the ground.").withStyle(ChatFormatting.YELLOW));
            }
            remainingQty -= currentQty;
        }

        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.2f);

        int newBalance = EconomyManager.getInstance().getBalance(player.getUUID());

        player.sendSystemMessage(Component.literal("[Purchase Complete] ")
            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
            .append(Component.literal(shopItem.displayName.split(" x")[0] + " ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(totalQty + " items").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
            .append(Component.literal(" for ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", totalPrice)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" (" + clickType + " / Balance: " + String.format("%,d", newBalance) + " Gold)").withStyle(ChatFormatting.WHITE)));
    }

    private static void processInstantSell(ServerPlayer player, ShopItem shopItem, int multiplier, String clickType) {
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(shopItem.itemId));
        if (item == null || item == Items.AIR) {
            item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(shopItem.fallbackItemId));
        }
        if (item == null || item == Items.AIR) {
            player.sendSystemMessage(Component.literal("Failed to load item — sale cancelled.").withStyle(ChatFormatting.RED));
            return;
        }

        // Count player inventory holdings
        int totalOwned = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                totalOwned += stack.getCount();
            }
        }

        int sellQty = 0;
        if (multiplier == -1) {
            // Bulk sell
            sellQty = totalOwned;
        } else {
            sellQty = shopItem.unitCount * multiplier;
        }

        if (sellQty <= 0) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
            player.sendSystemMessage(Component.literal("[Sell Failed] No items to sell in inventory!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            return;
        }

        if (totalOwned < sellQty) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
            player.sendSystemMessage(Component.literal("[Sell Failed] Not enough items in inventory!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            player.sendSystemMessage(Component.literal("   Requested: " + sellQty + " / Owned: " + totalOwned).withStyle(ChatFormatting.GRAY));
            return;
        }

        int currentPrice = MarketManager.getInstance().getCurrentPrice(shopItem.itemId, shopItem.basePrice);
        int sellPrice = (int) (currentPrice * 0.7);
        if (sellPrice < 1) sellPrice = 1;
        int totalEarnings = sellPrice * sellQty;

        // Deduct items from inventory
        int remainingToDeduct = sellQty;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                int count = stack.getCount();
                if (count <= remainingToDeduct) {
                    remainingToDeduct -= count;
                    player.getInventory().setItem(i, ItemStack.EMPTY);
                } else {
                    stack.shrink(remainingToDeduct);
                    remainingToDeduct = 0;
                }
                if (remainingToDeduct <= 0) break;
            }
        }

        EconomyManager.getInstance().addBalance(player.getUUID(), totalEarnings);

        // Register sale to cause price drop
        MarketManager.getInstance().registerSale(shopItem.itemId, sellQty, shopItem.basePrice);

        // Sale effects
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.2, 0.2, 0.2, 0.1);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.3f);

        int newBalance = EconomyManager.getInstance().getBalance(player.getUUID());

        String cleanName = shopItem.displayName.split(" x")[0];

        double changeRate = MarketManager.getInstance().getPriceChangeRate(shopItem.itemId, shopItem.basePrice);
        String trend = "";
        if (changeRate > 0) {
            trend = String.format(" (+%.1f%%)", changeRate);
        } else if (changeRate < 0) {
            trend = String.format(" (-%.1f%%)", Math.abs(changeRate));
        }

        player.sendSystemMessage(Component.literal("[Item Sold] ")
            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
            .append(Component.literal(cleanName + " ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(sellQty + " items").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
            .append(Component.literal(" sold for ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", totalEarnings)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" earned!" + trend + " (" + clickType + " / Balance: " + String.format("%,d", newBalance) + " Gold)").withStyle(ChatFormatting.WHITE)));
    }

    public static synchronized boolean addOrUpdateShopItem(String shopName, int slot, String itemId, int count, int price, String displayName, String description, String nbt) {
        List<ShopItem> list = shopsConfig.computeIfAbsent(shopName, k -> new ArrayList<>());
        list.removeIf(item -> item.slot == slot);
        list.add(new ShopItem(slot, itemId, itemId, count, price, displayName, description, nbt));

        return saveShopsConfig();
    }

    public static synchronized boolean removeShopItemAtSlot(String shopName, int slot) {
        List<ShopItem> list = shopsConfig.get(shopName);
        if (list == null) return false;

        boolean removed = list.removeIf(item -> item.slot == slot);
        if (removed) {
            return saveShopsConfig();
        }
        return false;
    }

    private static boolean saveShopsConfig() {
        try {
            File file = new File(CONFIG_PATH);
            file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(shopsConfig, writer);
            }
            reloadConfigWithResult();
            return true;
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to save shops configuration", e);
            return false;
        }
    }
}
