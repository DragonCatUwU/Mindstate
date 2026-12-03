package com.mindstate.symptom;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 当前躯体化症状的位掩码（见 {@link Symptom#bit()}）。 */
public record SyncSymptomPayload(int mask) implements CustomPacketPayload {
    public static final Type<SyncSymptomPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("mindstate", "sync_symptoms"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncSymptomPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> buffer.writeVarInt(payload.mask()),
                    buffer -> new SyncSymptomPayload(buffer.readVarInt()));

    @Override
    public Type<SyncSymptomPayload> type() {
        return TYPE;
    }
}
