package com.vibecraft.rating;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerNpcRenderer extends MobRenderer<PlayerNpcEntity, PlayerModel<PlayerNpcEntity>> {

    private static final Map<String, GameProfile> PROFILE_CACHE = new HashMap<>();

    public PlayerNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerNpcEntity entity) {
        String skinOwner = entity.getSkinOwner();
        if (skinOwner == null || skinOwner.isEmpty()) {
            return ResourceLocation.parse("minecraft:textures/entity/player/wide/steve.png");
        }

        try {
            GameProfile profile;
            if (skinOwner.startsWith("url:")) {
                String url = skinOwner.substring(4);
                profile = PROFILE_CACHE.computeIfAbsent(skinOwner, k -> {
                    GameProfile p = new GameProfile(UUID.randomUUID(), "CustomSkin");
                    String b64 = getBase64FromUrl(url);
                    p.getProperties().put("textures", new com.mojang.authlib.properties.Property("textures", b64));
                    return p;
                });
            } else if (skinOwner.startsWith("base64:")) {
                String b64 = skinOwner.substring(7);
                profile = PROFILE_CACHE.computeIfAbsent(skinOwner, k -> {
                    GameProfile p = new GameProfile(UUID.randomUUID(), "CustomSkin");
                    p.getProperties().put("textures", new com.mojang.authlib.properties.Property("textures", b64));
                    return p;
                });
            } else if (skinOwner.contains(":")) {
                String[] parts = skinOwner.split(":");
                String name = parts[0];
                UUID uuid = UUID.fromString(parts[1]);

                profile = PROFILE_CACHE.computeIfAbsent(skinOwner, k -> new GameProfile(uuid, name));
            } else {
                profile = PROFILE_CACHE.computeIfAbsent(skinOwner, k -> new GameProfile(UUID.randomUUID(), skinOwner));
            }

            var skinTextures = Minecraft.getInstance().getSkinManager().getInsecureSkin(profile);
            if (skinTextures != null && skinTextures.texture() != null) {
                return skinTextures.texture();
            }
        } catch (Exception e) {
            // Fallback
        }

        return ResourceLocation.parse("minecraft:textures/entity/player/wide/steve.png");
    }

    private static String getBase64FromUrl(String url) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
        return java.util.Base64.getEncoder().encodeToString(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
