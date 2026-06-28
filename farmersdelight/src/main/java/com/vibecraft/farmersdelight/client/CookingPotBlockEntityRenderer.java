package com.vibecraft.farmersdelight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vibecraft.farmersdelight.accessor.CookingPotStateAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;

public class CookingPotBlockEntityRenderer implements BlockEntityRenderer<CookingPotBlockEntity> {

    private final Font font;

    public CookingPotBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(CookingPotBlockEntity entity, float tickDelta, PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay) {
        CookingPotStateAccessor accessor = (CookingPotStateAccessor) entity;
        int cookTime = accessor.getCookTime();
        int cookTimeTotal = accessor.getCookTimeTotal();

        if (cookTimeTotal <= 0 || cookTime <= 0) {
            return;
        }

        double percent = (double) cookTime / cookTimeTotal;
        if (percent > 1.0) percent = 1.0;

        int bars = (int) (percent * 10);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            if (i < bars) sb.append("?");
            else sb.append("?");
        }
        String progressText = String.format("?? [%s] %d%%", sb.toString(), (int) (percent * 100));

        poseStack.pushPose();
        // Position the progress text right above the cooking pot
        poseStack.translate(0.5f, 1.25f, 0.5f);

        // Rotate to face the client player camera
        Minecraft client = Minecraft.getInstance();
        poseStack.mulPose(client.getEntityRenderDispatcher().cameraOrientation());

        // Scale it down so it fits nicely
        poseStack.scale(-0.02f, -0.02f, 0.02f);

        Matrix4f matrix4f = poseStack.last().pose();
        float x = -font.width(progressText) / 2.0f;

        font.drawInBatch(
            Component.literal(progressText),
            x,
            0,
            0xFFFF55, // Gold color
            false,
            matrix4f,
            bufferSource,
            Font.DisplayMode.NORMAL,
            0,
            light
        );

        poseStack.popPose();
    }
}
