package com.vibecraft;

import com.vibecraft.event.VoucherUseHandler;
import com.vibecraft.rating.BalanceSyncPayload;
import com.vibecraft.rating.HudBalanceManager;
import com.vibecraft.rating.PlayerNpcEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Vibecraft Core 모드??메인 ?�버 초기??진입???�래?�입?�다.
 * <p>
 * ?�버 ?�명 주기 감�?, ?�킷 ?�록, 커스?� 명령???�록 �?HUD 백그?�운?????�스?�을 가?�합?�다.
 * </p>
 */
@Mod(Vibecraft.MOD_ID)
public class Vibecraft {
    public static final String MOD_ID = "vibecraft";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static MinecraftServer server;

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
        DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<PlayerNpcEntity>> PLAYER_NPC =
        ENTITY_TYPES.register("player_npc", () ->
            EntityType.Builder.of(PlayerNpcEntity::new, MobCategory.MISC)
                .sized(0.6f, 1.8f)
                .build("vibecraft:player_npc"));

    public Vibecraft(IEventBus modEventBus) {
        LOGGER.info("Vibecraft Core system initialized successfully! (Economy & Adventure)");

        // 1. Entity Type ?�록
        ENTITY_TYPES.register(modEventBus);

        // 2. Mod Bus ?�벤???�록 (?�이로드, ?�트리뷰??
        modEventBus.addListener(this::onRegisterPayloads);
        modEventBus.addListener(this::onEntityAttributeCreation);

        // 3. NeoForge Event Bus ?�록
        NeoForge.EVENT_BUS.register(this);

        // 4. ?�물 지??지???�표 ?�클�?충전 ?�벤???�들??기동
        NeoForge.EVENT_BUS.register(VoucherUseHandler.class);

        // 5. ?�점 NPC ?�릭 감�? 리스??가??        NeoForge.EVENT_BUS.register(com.vibecraft.event.NpcInteractListener.class);

        // 5-2. ?�폰 구역 ?�괴 불�? 보호 리스??가??        NeoForge.EVENT_BUS.register(com.vibecraft.event.SpawnProtectionListener.class);

        // 5-3. ?�유지 �?�� ?�이?�베?�스 로드 �?보호/?�문??리스??가??        com.vibecraft.rating.LandManager.getInstance();
        NeoForge.EVENT_BUS.register(com.vibecraft.event.DeedUseListener.class);
        NeoForge.EVENT_BUS.register(com.vibecraft.event.LandProtectionListener.class);

        // 6. ?�시�?HUD 1�??�기??�??��?줄러 ?�스??가??        NeoForge.EVENT_BUS.register(HudBalanceManager.class);
    }

    private void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
            BalanceSyncPayload.TYPE,
            BalanceSyncPayload.STREAM_CODEC,
            (payload, ctx) -> {}
        );
    }

    private void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(PLAYER_NPC.get(), PlayerNpcEntity.createMobAttributes().build());
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        server = event.getServer();
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        if (server == event.getServer()) {
            server = null;
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        com.vibecraft.rating.RatingCommand.register(event.getDispatcher());
        com.vibecraft.command.EconomyCommand.register(event.getDispatcher());
        com.vibecraft.command.TitleCommand.register(event.getDispatcher()); // /�?�� �?/hud 명령???�설 주입!
    }

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        // 7. ?�레?�어가 ?�버 ?�속 ???�전 �?�� ?�코?�보??3?� ?�동 ?�보 ?�동 갱신
        if (event.getEntity() instanceof ServerPlayer player) {
            com.vibecraft.rating.EconomyManager.getInstance().syncPlayerScoreboardTeam(player);
        }
    }
}
