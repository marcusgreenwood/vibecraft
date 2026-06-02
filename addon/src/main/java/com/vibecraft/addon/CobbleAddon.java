package com.vibecraft.addon;

import com.vibecraft.command.CobblePackCommand;
import com.vibecraft.event.PlayerConnectionListener;
import com.vibecraft.event.PokemonTokenUseHandler;
import com.vibecraft.event.StarterChosenListener;
import com.vibecraft.rating.AddonRatingCommand;
import com.vibecraft.rating.BattleEventsHandler;
import com.vibecraft.rating.MatchmakingQueue;
import com.vibecraft.rating.RatingManager;
import com.vibecraft.rating.TeamPreviewScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("cobble_addon")
public class CobbleAddon {
    public static final String MOD_ID = "cobble_addon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public CobbleAddon(IEventBus modBus) {
        LOGGER.info("Vibecraft Cobblemon Addon initialized successfully! (ELO & Packaging)");

        // Register this class for game events on the NeoForge event bus
        NeoForge.EVENT_BUS.register(this);

        // Register packaging right-click event handler
        NeoForge.EVENT_BUS.register(new PokemonTokenUseHandler());

        // Register Player Connection and disconnect listeners
        NeoForge.EVENT_BUS.register(new PlayerConnectionListener());

        // Register Matchmaking tick handler
        NeoForge.EVENT_BUS.register(new MatchmakingQueue());

        // Register TeamPreview tick handler
        NeoForge.EVENT_BUS.register(new TeamPreviewScreen());

        // Initialize ELO Rated Matchmaking Queue components
        RatingManager.getInstance();
        BattleEventsHandler.register();

        // Register Starter kit chosen reward listener
        StarterChosenListener.register();
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CobblePackCommand.register(event.getDispatcher());
        AddonRatingCommand.register(event.getDispatcher());
    }
}
