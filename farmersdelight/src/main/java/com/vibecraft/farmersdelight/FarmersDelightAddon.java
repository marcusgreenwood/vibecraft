package com.vibecraft.farmersdelight;

import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("farmersdelight_addon")
public class FarmersDelightAddon {
    public static final String MOD_ID = "farmersdelight_addon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public FarmersDelightAddon() {
        LOGGER.info("Initializing Vibecraft Farmer's Delight Cooking Pot Addon...");
    }
}
