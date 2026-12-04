package com.mindstate.client;

import com.mindstate.disease.DiseaseId;
import com.mindstate.symptom.Symptom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 视觉类躯体化症状的客户端表现：画面颤抖、手抖、视野模糊、呼吸急促、心悸音效、解离。
 *
 * <p>症状由服务端判定并同步位掩码（{@link com.mindstate.symptom.SyncSymptomPayload}），
 * 这里只负责"有没有"，不自己决定什么时候发作。
 */
public final class ClientSymptoms {
    private static int heartbeatTicks;
    private static int ruminationTicks;

    /** 抑郁发作时的摄影机迟滞强度（视角动作降低 40%）。 */
    private static float mddLag;

    /** 解离的摄影机缓动：强度 0..1 淡入淡出，避免症状开始/结束时瞬间跳变。 */
    private static float dissociation;
    private static boolean cameraInit;
    private static float smoothYaw;
    private static float smoothPitch;
    private static long lastFrameNanos;

    private ClientSymptoms() {}

    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        float dt = frameDelta();
        float yaw = event.getYaw();
        float pitch = event.getPitch();

        // 解离：摄影机平滑跟随（电影模式手感），转身时画面落后、停下后慢慢追上。
        if (ClientMind.hasSymptom(Symptom.DISSOCIATION)) {
            dissociation = Math.min(1.0F, dissociation + dt * 2.0F);
        } else {
            dissociation = Math.max(0.0F, dissociation - dt * 2.0F);
        }
        // 抑郁发作：视角动作整体降低 40%，用固定的摄影机迟滞表现。
        boolean mddActive = ClientMind.disease(DiseaseId.MDD) != null
                && ClientMind.disease(DiseaseId.MDD).load() >= 60.0F;
        float mddTarget = mddActive ? 0.4F : 0.0F;
        mddLag += (mddTarget - mddLag) * Math.min(1.0F, dt * 2.0F);
        float lag = Math.max(dissociation, mddLag);
        if (lag > 0.001F) {
            if (!cameraInit) {
                cameraInit = true;
                smoothYaw = yaw;
                smoothPitch = pitch;
            }
            float k = 3.0F + 2.5F * lag;
            float alpha = 1.0F - (float) Math.exp(-k * dt);
            smoothYaw += Mth.wrapDegrees(yaw - smoothYaw) * alpha;
            smoothPitch += (pitch - smoothPitch) * alpha;

            // 电影摄影机式缓动：只做"跟随延迟"，不加任何持续漂移——不转视角时画面完全静止。
            yaw += (smoothYaw - yaw) * lag;
            pitch += (smoothPitch - pitch) * lag;
        } else {
            cameraInit = false;
        }

        boolean shake = ClientMind.hasSymptom(Symptom.SCREEN_SHAKE);
        boolean tremor = ClientMind.hasSymptom(Symptom.TREMOR);
        if (shake || tremor) {
            double time = (minecraft.player.tickCount + event.getPartialTick()) * 0.05;
            if (shake) {
                yaw += (float) (Math.sin(time * 1.3) * 0.6 + Math.sin(time * 3.7) * 0.25);
                pitch += (float) (Math.cos(time * 1.1) * 0.5 + Math.sin(time * 4.1) * 0.2);
            }
            if (tremor) {
                yaw += (float) (Math.sin(time * 7.9) * 0.18);
                pitch += (float) (Math.cos(time * 6.3) * 0.15);
            }
        }

        if (yaw != event.getYaw() || pitch != event.getPitch()) {
            event.setYaw(yaw);
            event.setPitch(pitch);
        }
    }

    private static float frameDelta() {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : (now - lastFrameNanos) / 1.0E9F;
        lastFrameNanos = now;
        return Mth.clamp(dt, 0.0F, 0.1F);
    }

    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        boolean blur = ClientMind.hasSymptom(Symptom.VISION_BLUR);
        boolean breathing = ClientMind.hasSymptom(Symptom.BREATHING);
        float delta = 0.0F;
        if (blur) {
            double time = (minecraft.player.tickCount + event.getPartialTick()) * 0.05;
            delta += (float) (Math.sin(time * 0.9) * 2.5);
        }
        if (breathing) {
            double time = (minecraft.player.tickCount + event.getPartialTick()) * 0.05;
            delta += (float) (Math.sin(time * 1.6) * 3.0);
        }
        if (delta != 0.0F) {
            event.setFOV(event.getFOV() + delta);
        }
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        // 反刍思维：抑郁发作时每隔 30 秒弹一句内心独白（仅客户端本地提示）。
        if (ClientMind.hasSymptom(Symptom.RUMINATION)) {
            if (++ruminationTicks % 600 == 0 && minecraft.player != null) {
                int line = 1 + minecraft.player.getRandom().nextInt(3);
                minecraft.player.displayClientMessage(
                        Component.translatable("rumination.mindstate." + line), true);
            }
        } else {
            ruminationTicks = 0;
        }

        if (!ClientMind.hasSymptom(Symptom.PALPITATIONS)) {
            heartbeatTicks = 0;
            return;
        }
        if (++heartbeatTicks % 30 == 0) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.6F));
        }
    }
}
