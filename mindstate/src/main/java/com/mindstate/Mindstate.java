package com.mindstate;

import com.mojang.logging.LogUtils;
import com.mindstate.client.MindClient;
import com.mindstate.disease.DiseaseAttachments;
import com.mindstate.disease.DiseaseTicker;
import com.mindstate.symptom.SymptomManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;

@Mod(Mindstate.MODID)
public class Mindstate {
    public static final String MODID = "mindstate";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Mindstate(IEventBus modEventBus) {
        // mod bus：数据附件、payload 类型、客户端 HUD 层。
        MindAttachments.register(modEventBus);
        DiseaseAttachments.register(modEventBus);
        modEventBus.addListener(MindNetwork::register);
        // game bus：命令、玩家登录/复活/每 tick 同步、行为联动事件。
        NeoForge.EVENT_BUS.addListener(MindCommands::register);
        NeoForge.EVENT_BUS.addListener(Mindstate::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(Mindstate::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(Mindstate::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Mindstate::onClone);

        NeoForge.EVENT_BUS.addListener(MindSimulator::onDamage);
        NeoForge.EVENT_BUS.addListener(MindSimulator::onAttack);
        NeoForge.EVENT_BUS.addListener(MindSimulator::onMobKill);
        NeoForge.EVENT_BUS.addListener(MindSimulator::onBreakBlock);
        NeoForge.EVENT_BUS.addListener(MindSimulator::onUseItemFinish);
        NeoForge.EVENT_BUS.addListener(MindSimulator::onWakeUp);
        NeoForge.EVENT_BUS.addListener(MindSimulator::onLogout);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            MindClient.init(modEventBus);
        }
        LOGGER.info("{} initialized", MODID);
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MindNetwork.send(player, player.getData(MindAttachments.MIND));
            MindNetwork.sendDiseases(player);
            MindNetwork.sendSymptoms(player, 0);
        }
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SymptomManager.clear(player);
            MddDebuff.clear(player);
            VentHandler.forget(player.getUUID());
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (player.tickCount % 20 != 0) {
            return;
        }
        // 每秒结算一次行为联动、病情与躯体化症状，然后把最新数值同步给客户端。
        MindSimulator.tick(player);
        DiseaseTicker.tick(player);
        SymptomManager.tick(player);
        MddDebuff.tick(player);
        VentHandler.involuntaryTick(player);
        MindNetwork.send(player, player.getData(MindAttachments.MIND));
        MindNetwork.sendDiseases(player);
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getOriginal() instanceof ServerPlayer original) {
            SymptomManager.clear(player);
            player.setData(MindAttachments.MIND, original.getData(MindAttachments.MIND));
            player.setData(DiseaseAttachments.DISEASES, original.getData(DiseaseAttachments.DISEASES));
            if (event.isWasDeath()) {
                MindSimulator.onDeathRespawn(player);
            }
        }
    }
}
