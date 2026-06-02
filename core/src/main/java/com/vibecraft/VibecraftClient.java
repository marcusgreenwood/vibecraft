package com.vibecraft;

import com.vibecraft.rating.BalanceSyncPayload;
import com.vibecraft.rating.PlayerNpcRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Vibecraft Core???�라?�언???�이???�용 모드 초기???�래?�입?�다.
 * <p>
 * ?�버?�서 ?�기???�킷??캐싱?�며, ?�면 ?�쪽 ?�단(?�는 커스?� ?�치)?? * 초소??컴팩??16x16px ?�킨 HUD?� ?�명??배경??�?�� ?�벨??겹침 간섭 ?�이 ?�시�??�로?�합?�다.
 * </p>
 */
@EventBusSubscriber(modid = Vibecraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class VibecraftClient {

    // ?�라?�언???�이??캐시
    public static int balance = 0;
    public static String title = "";
    public static boolean hasTitle = false;
    public static int delta = 0;
    public static long deltaExpireTime = 0;
    public static boolean hudEnabled = true;

    // ?�적 HUD ?�이?�웃 ?��? ?�프??캐시 (기본 X: 8, Y: 8)
    public static int hudX = 8;
    public static int hudY = 8;

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        // 1. S2C ?�기???�킷 ?�신�??�록
        event.registrar("1").playToClient(
            BalanceSyncPayload.TYPE,
            BalanceSyncPayload.STREAM_CODEC,
            VibecraftClient::handleBalanceSync
        );
    }

    private static void handleBalanceSync(BalanceSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            balance = payload.balance();
            title = payload.title();
            hasTitle = payload.hasTitle();
            delta = payload.delta();
            deltaExpireTime = payload.deltaExpireTime();
            hudEnabled = payload.hudEnabled();
            hudX = payload.hudX();
            hudY = payload.hudY();
        });
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // 3. 커스?� ?�레?�어 NPC ?�더???�록
        event.registerEntityRenderer(Vibecraft.PLAYER_NPC.get(), PlayerNpcRenderer::new);
    }
}
