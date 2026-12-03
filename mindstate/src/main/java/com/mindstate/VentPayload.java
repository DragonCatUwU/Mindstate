package com.mindstate;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 客户端 -> 服务端：触发一次释放动作。没有数据，只做触发。 */
public record VentPayload() implements CustomPacketPayload {
    public static final VentPayload INSTANCE = new VentPayload();
    public static final Type<VentPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, "vent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VentPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
