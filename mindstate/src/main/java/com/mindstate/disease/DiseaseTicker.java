package com.mindstate.disease;

import com.mindstate.MindAttachments;
import com.mindstate.MindData;
import com.mindstate.Mindstate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 病情结算：每个疾病各自一条负荷曲线（EMA 平滑），每跨过一个游戏日做一次日结算
 * （阶段状态机 + 诊断门控 + 缓解/复发）。
 *
 * <p>所有疾病共用同一套阶段机与阈值，差异只在 {@link DiseaseProfile}：权重、参考幅度、
 * 睡眠是否双向、诊断门控要求。
 *
 * <p>缓解按用户拍板的口径：已诊断 + 负荷 &lt; 30 持续 {@link #REMISSION_DAYS} 个治疗日才算缓解；
 * 抑郁缓解后若心境低于基线 10 点（−10）连续 {@link #MDD_RELAPSE_DAYS} 天，回到前驱期。
 */
public final class DiseaseTicker {
    public static final int PRODROMAL_THRESHOLD = 30;
    public static final int ACUTE_THRESHOLD = 60;
    public static final int SEVERE_THRESHOLD = 80;
    public static final int HYSTERESIS = 10;
    /** 前驱及以上（负荷 ≥30）且诊断门控达标，连续多少治疗日自动确诊。 */
    public static final int DIAGNOSIS_DAYS = 7;
    public static final int ACUTE_DAYS = 3;
    public static final int DOWNGRADE_DAYS = 2;
    public static final int REMISSION_DAYS = 7;
    public static final int CONSOLIDATION_DAYS = 14;
    public static final int MAINTENANCE_DAYS = 24;
    /** 抑郁复发：缓解后心境连续低于 −10 的天数。 */
    public static final int MDD_RELAPSE_DAYS = 5;
    public static final float MDD_RELAPSE_MOOD = -10.0F;

    /** 每秒向目标负荷靠拢 1.6%，约 60 秒走完一个时间常数（与四属性 EMA 同口径）。 */
    private static final float SMOOTHING = 0.016F;
    private static final long TICKS_PER_DAY = 24000L;
    /** 单次结算最多回滚的游戏日数（防止改系统时间/长期未登录造成大跳）。 */
    private static final long MAX_ROLLOVER_DAYS = 60L;

    private DiseaseTicker() {}

    public static DiseaseState state(ServerPlayer player, DiseaseId id) {
        return player.getData(DiseaseAttachments.DISEASES).get(id);
    }

    public static void setState(ServerPlayer player, DiseaseId id, DiseaseState state) {
        player.setData(DiseaseAttachments.DISEASES,
                player.getData(DiseaseAttachments.DISEASES).with(id, state));
    }

    /** 服务端每秒调用一次：所有疾病各走一步。 */
    public static void tick(ServerPlayer player) {
        long day = player.level().getDayTime() / TICKS_PER_DAY;
        for (DiseaseProfile profile : DiseaseProfile.ALL) {
            DiseaseState state = state(player, profile.id());
            MindData mind = player.getData(MindAttachments.MIND);
            float target = profile.load(mind, state.above60Days());
            DiseaseState next = state.withLoad(state.load() + (target - state.load()) * SMOOTHING);

            if (next.lastDay() < 0L) {
                next = next.withLastDay(day);
            } else if (day > next.lastDay()) {
                long steps = Math.min(MAX_ROLLOVER_DAYS, day - next.lastDay());
                for (long i = 0; i < steps; i++) {
                    next = rollover(player, profile, next, next.lastDay() + 1L);
                }
            }
            setState(player, profile.id(), next);
        }
    }

    /** 快进若干个治疗日（命令用）。不推进世界时间，只推进结算日。 */
    public static void skipDays(ServerPlayer player, int days) {
        long base = Math.max(player.level().getDayTime() / TICKS_PER_DAY, 0L);
        long start = base;
        for (DiseaseProfile profile : DiseaseProfile.ALL) {
            DiseaseState state = state(player, profile.id());
            long day = state.lastDay() < 0L ? base : Math.max(start, state.lastDay());
            for (int i = 0; i < Math.min(Math.max(days, 0), 3650); i++) {
                state = rollover(player, profile, state, ++day);
            }
            setState(player, profile.id(), state.withLastDay(day));
        }
    }

    public static void reset(ServerPlayer player, DiseaseId id) {
        long day = player.level().getDayTime() / TICKS_PER_DAY;
        setState(player, id, DiseaseState.initial().withLastDay(day));
    }

    public static void diagnose(ServerPlayer player, DiseaseId id) {
        setState(player, id, state(player, id).withDiagnosed(true));
    }

    public static void treat(ServerPlayer player, DiseaseId id, int days) {
        DiseaseState state = state(player, id);
        float load = Math.max(0.0F, state.load() - 1.5F * Math.max(1, days));
        setState(player, id, state.withLoad(load));
    }

    /** 日结算：先按当前属性重算当日负荷，再更新连续天数计数，最后按状态机迁移阶段。 */
    private static DiseaseState rollover(ServerPlayer player, DiseaseProfile profile, DiseaseState state, long day) {
        MindData mind = player.getData(MindAttachments.MIND);
        float load = profile.load(mind, state.above60Days());
        int highLoad = load >= PRODROMAL_THRESHOLD ? state.highLoadDays() + 1 : 0;
        int above60 = load >= ACUTE_THRESHOLD ? state.above60Days() + 1 : 0;
        int below60 = load < ACUTE_THRESHOLD ? state.below60Days() + 1 : 0;
        int below30 = load < PRODROMAL_THRESHOLD ? state.below30Days() + 1 : 0;
        int below20 = load < PRODROMAL_THRESHOLD - HYSTERESIS ? state.below20Days() + 1 : 0;
        boolean gateOk = load >= PRODROMAL_THRESHOLD
                && profile.dominantShare(mind) >= profile.gateShare();
        int gateDays = gateOk ? state.gateDays() + 1 : 0;
        int moodLowDays = mind.mood() < MDD_RELAPSE_MOOD ? state.moodLowDays() + 1 : 0;

        DiseasePhase phase = state.phase();
        DiseasePhase next = phase;
        long onset = state.onsetDay();
        int phaseDays = state.phaseDays() + 1;

        switch (phase) {
            case SUSCEPTIBLE -> {
                if (load >= PRODROMAL_THRESHOLD) {
                    next = DiseasePhase.PRODROMAL;
                    onset = day;
                    phaseDays = 0;
                }
            }
            case PRODROMAL -> {
                if (load >= ACUTE_THRESHOLD && above60 >= ACUTE_DAYS) {
                    next = DiseasePhase.ACUTE;
                    phaseDays = 0;
                } else if (load < PRODROMAL_THRESHOLD - HYSTERESIS && below20 >= DOWNGRADE_DAYS) {
                    next = DiseasePhase.SUSCEPTIBLE;
                    onset = -1L;
                    phaseDays = 0;
                }
            }
            case ACUTE -> {
                if (state.diagnosed() && load < ACUTE_THRESHOLD && below60 >= DOWNGRADE_DAYS) {
                    next = DiseasePhase.CONSOLIDATION;
                    phaseDays = 0;
                } else if (!state.diagnosed() && load < PRODROMAL_THRESHOLD + 20.0F
                        && below60 >= DOWNGRADE_DAYS) {
                    next = DiseasePhase.PRODROMAL;
                    phaseDays = 0;
                }
            }
            case CONSOLIDATION -> {
                if (phaseDays >= CONSOLIDATION_DAYS) {
                    next = DiseasePhase.MAINTENANCE;
                    phaseDays = 0;
                }
            }
            case MAINTENANCE -> {
                // 维持期不自动转段：缓解由下面的全局规则判定，复发由 load ≥ 60 触发。
            }
            case REMISSION -> {
                if (profile.id() == DiseaseId.MDD && moodLowDays >= MDD_RELAPSE_DAYS) {
                    // 抑郁复发：缓解后心境持续低于基线 10 点 5 天，回到前驱期。
                    next = DiseasePhase.PRODROMAL;
                    onset = day;
                    phaseDays = 0;
                } else if (load >= ACUTE_THRESHOLD) {
                    next = DiseasePhase.ACUTE;
                    phaseDays = 0;
                }
            }
        }

        boolean diagnosed = state.diagnosed();
        if (!diagnosed && gateDays >= DIAGNOSIS_DAYS && next != DiseasePhase.SUSCEPTIBLE) {
            diagnosed = true;
            player.displayClientMessage(Component.translatable("disease.mindstate.diagnosed",
                    Component.translatable(profile.id().translationKey()),
                    Component.literal(Integer.toString(DIAGNOSIS_DAYS)))
                    .withStyle(ChatFormatting.GOLD), false);
        }

        if (state.diagnosed()
                && load < PRODROMAL_THRESHOLD
                && below30 >= REMISSION_DAYS
                && next != DiseasePhase.SUSCEPTIBLE
                && next != DiseasePhase.PRODROMAL
                && next != DiseasePhase.REMISSION) {
            next = DiseasePhase.REMISSION;
            phaseDays = 0;
        }

        if (next != phase) {
            player.displayClientMessage(Component.translatable("disease.mindstate.phase_changed",
                    Component.translatable(next.translationKey()),
                    Component.translatable(profile.id().translationKey()))
                    .withStyle(ChatFormatting.GOLD), false);
            Mindstate.LOGGER.debug("{} phase {} -> {} at day {}", profile.id(), phase, next, day);
        }

        return new DiseaseState(load, next, phaseDays, highLoad, above60, below60, below30, below20,
                gateDays, moodLowDays, diagnosed, day, onset);
    }
}
