package com.vibecraft.rating;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * ?�버?�서 ?�라?�언?�로 ?�레?�어??보유 ?�액, 커스?� �?��, ?��? 변?�값, HUD ?�정?? * 비롯?�여 ?�시�??��? 좌표�?X, Y)???�기?�하�??�한 1.21.1 ?�환 커스?� ?�킷 ?�이로드 객체?�니??
 * <p>
 * ?�플 개수 ?�약?�로 ?�한 컴파???�러�??�천 방어?�기 ?�해 ?�동 ?�코???�코??코덱(Manual Codec)???�재?�습?�다.
 * </p>
 */
public record BalanceSyncPayload(
    int balance,
    String title,
    boolean hasTitle,
    int delta,
    long deltaExpireTime,
    boolean hudEnabled,
    int hudX,
    int hudY
) implements CustomPacketPayload {

    public static final Type<BalanceSyncPayload> TYPE = new Type<>(ResourceLocation.parse("vibecraft:balance_sync"));

    // ?�플 ?�약(최�? 6�????�파?�기 ?�해 ?�동 코덱 직렬??구현 ?�용
    public static final StreamCodec<RegistryFriendlyByteBuf, BalanceSyncPayload> STREAM_CODEC = new StreamCodec<RegistryFriendlyByteBuf, BalanceSyncPayload>() {
        @Override
        public BalanceSyncPayload decode(RegistryFriendlyByteBuf buf) {
            int balance = buf.readInt();
            String title = buf.readUtf();
            boolean hasTitle = buf.readBoolean();
            int delta = buf.readInt();
            long deltaExpireTime = buf.readLong();
            boolean hudEnabled = buf.readBoolean();
            int hudX = buf.readInt();
            int hudY = buf.readInt();
            return new BalanceSyncPayload(balance, title, hasTitle, delta, deltaExpireTime, hudEnabled, hudX, hudY);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, BalanceSyncPayload value) {
            buf.writeInt(value.balance());
            buf.writeUtf(value.title());
            buf.writeBoolean(value.hasTitle());
            buf.writeInt(value.delta());
            buf.writeLong(value.deltaExpireTime());
            buf.writeBoolean(value.hudEnabled());
            buf.writeInt(value.hudX());
            buf.writeInt(value.hudY());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
