package com.mindstate.disease;

import com.mindstate.Mindstate;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 病情同步：每个疾病一条记录，只带客户端展示需要的负荷/阶段/是否已诊断。 */
public record SyncDiseasePayload(List<Entry> entries) implements CustomPacketPayload {

    /** 单个疾病的展示数据。 */
    public record Entry(DiseaseId id, float load, byte phase, boolean diagnosed) {}

    public static final CustomPacketPayload.Type<SyncDiseasePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, "sync_disease"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncDiseasePayload> STREAM_CODEC =
            StreamCodec.of(SyncDiseasePayload::write, SyncDiseasePayload::read);

    private static void write(RegistryFriendlyByteBuf buf, SyncDiseasePayload payload) {
        buf.writeVarInt(payload.entries().size());
        for (Entry entry : payload.entries()) {
            buf.writeVarInt(entry.id().ordinal());
            buf.writeFloat(entry.load());
            buf.writeByte(entry.phase());
            buf.writeBoolean(entry.diagnosed());
        }
    }

    private static SyncDiseasePayload read(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        DiseaseId[] ids = DiseaseId.values();
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            int ordinal = buf.readVarInt();
            DiseaseId id = ordinal >= 0 && ordinal < ids.length ? ids[ordinal] : DiseaseId.GAD;
            entries.add(new Entry(id, buf.readFloat(), buf.readByte(), buf.readBoolean()));
        }
        return new SyncDiseasePayload(List.copyOf(entries));
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
