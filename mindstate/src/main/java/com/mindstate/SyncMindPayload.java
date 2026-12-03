package com.mindstate;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端 -> 客户端：同步四属性当前值与当前生效的行为/环境因素。
 *
 * <p>客户端处理器在 RegisterClientPayloadHandlersEvent 中注册（见 client.MindClient），
 * 因此这里的 playToClient 注册不需要携带处理器。
 */
public record SyncMindPayload(float mood, float anxiety, float energy, float sleep,
                              int factors) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncMindPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, "sync_mind"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncMindPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, SyncMindPayload::mood,
            ByteBufCodecs.FLOAT, SyncMindPayload::anxiety,
            ByteBufCodecs.FLOAT, SyncMindPayload::energy,
            ByteBufCodecs.FLOAT, SyncMindPayload::sleep,
            ByteBufCodecs.VAR_INT, SyncMindPayload::factors,
            SyncMindPayload::new);

    public static SyncMindPayload of(MindData data, int factors) {
        return new SyncMindPayload(data.mood(), data.anxiety(), data.energy(), data.sleep(), factors);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
