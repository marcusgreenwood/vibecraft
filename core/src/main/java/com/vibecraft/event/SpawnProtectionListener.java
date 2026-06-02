package com.vibecraft.event;

import com.vibecraft.rating.SpawnProtectionManager;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class SpawnProtectionListener {

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        // 1. 블록 ?�괴 감�? �?보호
        if (SpawnProtectionManager.isProtected((Level) event.getLevel(), event.getPos(), event.getPlayer())) {
            event.getPlayer().displayClientMessage(
                Component.literal("???�폰 보호 구역 ?��??�서??블록???�괴?????�습?�다!").withStyle(ChatFormatting.RED),
                true
            );
            event.setCanceled(true); // ?�괴 취소
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        // 2. 블록 ?�치 �??�호?�용 감�? �?보호 (?�클�?배치, �??�바 ?�동????
        if (SpawnProtectionManager.isProtected((Level) event.getLevel(), event.getPos(), event.getEntity())) {
            event.getEntity().displayClientMessage(
                Component.literal("???�폰 보호 구역 ?��??�서??블록???�치?�거???�정?????�습?�다!").withStyle(ChatFormatting.RED),
                true
            );
            event.setCanceled(true); // ?�치/?�정 취소
        }
    }
}
