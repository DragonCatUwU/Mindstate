package com.mindstate;

import com.mindstate.disease.DiseaseAttachments;
import com.mindstate.disease.DiseasePhase;
import com.mindstate.disease.DiseaseProfile;
import com.mindstate.disease.DiseaseState;
import com.mindstate.disease.SyncDiseasePayload;
import com.mindstate.symptom.SyncSymptomPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 网络注册与发送入口（双端共用，不引用任何客户端类）。 */
public final class MindNetwork {
    public static final String VERSION = "1";

    private MindNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        // 只登记 payload 类型与编解码器；客户端处理器在 RegisterClientPayloadHandlersEvent 中补上。
        event.registrar(VERSION).playToClient(SyncMindPayload.TYPE, SyncMindPayload.STREAM_CODEC);
        event.registrar(VERSION).playToClient(SyncDiseasePayload.TYPE, SyncDiseasePayload.STREAM_CODEC);
        event.registrar(VERSION).playToClient(SyncSymptomPayload.TYPE, SyncSymptomPayload.STREAM_CODEC);
        // 释放动作：客户端只发“我按满了 2 秒”，物品与冷却校验都在服务端做。
        event.registrar(VERSION).playToServer(VentPayload.TYPE, VentPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        VentHandler.apply(player);
                    }
                }));
    }

    public static void send(ServerPlayer player, MindData data) {
        send(player, data, MindSimulator.factors(player));
    }

    public static void send(ServerPlayer player, MindData data, int factors) {
        PacketDistributor.sendToPlayer(player, SyncMindPayload.of(data, factors));
    }

    /** 把所有非空病情打包发一次。 */
    public static void sendDiseases(ServerPlayer player) {
        List<SyncDiseasePayload.Entry> entries = new ArrayList<>();
        for (DiseaseProfile profile : DiseaseProfile.ALL) {
            DiseaseState state = player.getData(DiseaseAttachments.DISEASES).get(profile.id());
            if (state.phase() == DiseasePhase.SUSCEPTIBLE && state.load() <= 0.01F) {
                continue;
            }
            entries.add(new SyncDiseasePayload.Entry(profile.id(), state.load(),
                    (byte) state.phase().ordinal(), state.diagnosed()));
        }
        PacketDistributor.sendToPlayer(player, new SyncDiseasePayload(entries));
    }

    public static void sendSymptoms(ServerPlayer player, int mask) {
        PacketDistributor.sendToPlayer(player, new SyncSymptomPayload(mask));
    }
}
