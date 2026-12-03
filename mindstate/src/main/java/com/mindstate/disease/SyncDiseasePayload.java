package com.mindstate.disease;

import com.mindstate.Mindstate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 病情同步：只发客户端展示需要的负荷/阶段/是否已诊断。 */
public record SyncDiseasePayload(float load, byte phase, boolean diagnosed) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncDiseasePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, "sync_disease"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncDiseasePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, SyncDiseasePayload::load,
                    ByteBufCodecs.BYTE, SyncDiseasePayload::phase,
                    ByteBufCodecs.BOOL, SyncDiseasePayload::diagnosed,
                    SyncDiseasePayload::new);

    public static SyncDiseasePayload of(DiseaseState state) {
        return new SyncDiseasePayload(state.load(), (byte) state.phase().ordinal(), state.diagnosed());
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
