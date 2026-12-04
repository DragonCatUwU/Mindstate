package com.mindstate;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseaseTicker;
import com.mindstate.symptom.Symptom;
import com.mindstate.symptom.SymptomManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.LightLayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 四属性与游戏内状态/行为的联动（服务端）。
 *
 * <p>数值规则按"每秒"结算，由 {@link Mindstate} 在玩家 tick 中每 20 tick 调用一次；
 * 一次性事件（受伤、进食、战斗、采掘、醒来）由对应 NeoForge 事件直接改数值。
 *
 * <p>规则与 DESIGN.md 的 §6.2 耦合、§20 数值基线对齐：数值向基线缓慢回归，环境与行为
 * 只推偏离；所有结果都会 clamp 回各自量程。
 */
public final class MindSimulator {
    // ---- 每秒持续结算的速率（单位：属性点/秒；1 治疗日 ≈ 20 分钟 = 1200 秒） ----
    private static final float ENERGY_AWAKE = 0.006F;
    private static final float SLEEP_AWAKE = 0.006F;
    private static final float SPRINT_ENERGY = 0.006F;
    private static final float HUNGER_ENERGY = 0.006F;
    private static final float HUNGER_ANXIETY = 0.006F;
    private static final float NIGHT_ANXIETY_OUTSIDE = 0.005F;
    private static final float NIGHT_ANXIETY_INSIDE = 0.0025F;
    private static final float DARK_ANXIETY = 0.003F;
    private static final float HOSTILE_ANXIETY = 0.006F;
    /** 附近没有敌对生物时，压力缓慢回落（略大于清醒漂移，净效果为下降）。 */
    private static final float NO_HOSTILE_RELIEF = 0.006F;
    /** 猫/狗在身边时的额外安抚。 */
    private static final float PET_RELIEF = 0.004F;
    private static final float LOW_HEALTH_ANXIETY = 0.008F;
    private static final float LOW_HEALTH_MOOD = 0.004F;
    private static final float COUPLING_ANXIETY_TO_MOOD = 0.002F;
    private static final float COUPLING_ANXIETY_TO_SLEEP = 0.002F;
    private static final float COUPLING_SLEEP_TO_MOOD = 0.002F;
    private static final float COUPLING_SLEEP_TO_ENERGY = 0.001F;
    private static final float COUPLING_MOOD_TO_ENERGY = 0.002F;
    private static final float MANIC_MOOD_GAIN = 0.002F;
    private static final float ANXIETY_REGRESSION = 0.0015F;
    private static final float MOOD_REGRESSION = 0.0015F;
    /** 所有玩家清醒时焦虑自然上升（≈6/治疗日）：焦虑症患者会被这条斜率慢慢推过 60。 */
    private static final float ANXIETY_AWAKE_DRIFT = 0.005F;

    // ---- 一次性事件的冲击（单位：属性点；单次最多 3 点，避免"一刀见底"） ----
    private static final float HURT_ANXIETY = 1.2F;
    private static final float HURT_ANXIETY_PER_DAMAGE = 0.12F;
    private static final float HURT_ANXIETY_CAP = 3.0F;
    private static final float HURT_MOOD = 0.8F;
    private static final float HURT_MOOD_PER_DAMAGE = 0.08F;
    private static final float HURT_MOOD_CAP = 2.0F;
    /** 受伤冲击的最小间隔（tick）：持续伤害（火/岩浆/虚空）每 10 tick 结算一次，不设间隔会把焦虑瞬间堆满。 */
    private static final long HURT_COOLDOWN_TICKS = 40L;
    private static final float ATTACK_ANXIETY = 0.15F;
    private static final float ATTACK_ENERGY = 0.15F;
    private static final float MINE_ENERGY = 0.08F;
    private static final float EAT_MOOD = 0.6F;
    private static final float EAT_ANXIETY = 0.3F;
    private static final float EAT_ENERGY = 0.6F;
    private static final float WAKE_MOOD = 3.0F;
    private static final float WAKE_ANXIETY = 4.0F;
    private static final float WAKE_ENERGY = 12.0F;
    private static final float WAKE_SLEEP = 80.0F;
    private static final float DEATH_MOOD = 3.0F;
    private static final float DEATH_ANXIETY = 5.0F;

    // ---- 击败敌对生物的降压：每次 2 点，5 个游戏分钟（6000 tick）内最多 20 点 ----
    private static final float KILL_ANXIETY_RELIEF = 2.0F;
    private static final float KILL_RELIEF_CAP = 20.0F;
    private static final long KILL_WINDOW_TICKS = 6000L;

    // ---- 抑郁（MDD）行为：收益减半、久坐恶化、行为激活 ----
    /** 抑郁负荷达到前驱期即开始施加行为影响。 */
    private static final float MDD_ACTIVE_THRESHOLD = 30.0F;
    /** 活动（进食/战斗）带来的心境与精力收益在抑郁时打对折。 */
    private static final float MDD_ACTIVITY_PENALTY = 0.5F;
    /** 快感缺失时，进食的满足感再打对折。 */
    private static final float ANHEDONIA_PENALTY = 0.5F;
    /** 连续静止多少秒开始扣心境/精力。 */
    private static final int SEDENTARY_SECONDS = 180;
    private static final float SEDENTARY_MOOD = 0.005F;
    private static final float SEDENTARY_ENERGY = 0.005F;
    /** 累计多少秒建设性行为（移动/采掘/战斗）给一次行为激活奖励。 */
    private static final int ACTIVITY_REWARD_SECONDS = 300;
    private static final float ACTIVITY_REWARD_MOOD = 2.0F;
    /** 行为激活每日奖励上限次数。 */
    private static final int ACTIVITY_REWARD_CAP = 3;

    // ---- 因素显示的近期行为窗口（tick） ----
    private static final long RECENT_ACTION_WINDOW = 100L;
    private static final long SLEPT_WELL_WINDOW = 1200L;

    private static final Map<UUID, Recent> RECENT = new ConcurrentHashMap<>();
    /** 击败敌对生物的降压窗口：lastKill 时间戳 + 已用额度。 */
    private static final Map<UUID, KillWindow> KILLS = new ConcurrentHashMap<>();

    private record KillWindow(long start, float used) {}

    /** 抑郁行为追踪：上次位置、连续静止秒数、连续活动秒数、当日已发奖励。 */
    private record Activity(double lastX, double lastZ, boolean initialized, int sedentarySeconds,
                            int activeSeconds, int rewardsToday, long rewardDay) {
        static Activity create(ServerPlayer player) {
            return new Activity(player.getX(), player.getZ(), true, 0, 0, 0, -1L);
        }
    }

    private static final Map<UUID, Activity> ACTIVITY = new ConcurrentHashMap<>();

    private record Recent(long attack, long mine, long hurt, long wake, long kill) {
        static Recent empty() {
            return new Recent(-100_000L, -100_000L, -100_000L, -100_000L, -100_000L);
        }

        Recent withAttack(long now) {
            return new Recent(now, mine, hurt, wake, kill);
        }

        Recent withMine(long now) {
            return new Recent(attack, now, hurt, wake, kill);
        }

        Recent withHurt(long now) {
            return new Recent(attack, mine, now, wake, kill);
        }

        Recent withWake(long now) {
            return new Recent(attack, mine, hurt, now, kill);
        }

        Recent withKill(long now) {
            return new Recent(attack, mine, hurt, wake, now);
        }
    }

    private MindSimulator() {}

    /** 每 20 tick 由 Mindstate 调用一次。 */
    public static void tick(ServerPlayer player) {
        if (player.isSpectator() || player.isSleeping() || !player.isAlive()) {
            return;
        }
        MindData data = player.getData(MindAttachments.MIND);
        float mood = data.mood();
        float anxiety = data.anxiety();
        float energy = data.energy();
        float sleep = data.sleep();
        float dMood = 0.0F;
        float dAnxiety = 0.0F;
        float dEnergy = 0.0F;
        float dSleep = 0.0F;

        // 醒着就在消耗：精力和睡眠债随时间下降。
        dEnergy -= ENERGY_AWAKE;
        dSleep -= SLEEP_AWAKE;
        if (player.isSprinting()) {
            dEnergy -= SPRINT_ENERGY;
        }
        FoodData food = player.getFoodData();
        if (food.getFoodLevel() < 6) {
            dEnergy -= HUNGER_ENERGY;
            dAnxiety += HUNGER_ANXIETY;
        }

        // 环境：夜晚、黑暗、敌对生物、低生命都会推高焦虑。
        boolean night = isNight(player);
        if (night) {
            dAnxiety += player.level().canSeeSky(player.blockPosition()) ? NIGHT_ANXIETY_OUTSIDE : NIGHT_ANXIETY_INSIDE;
        }
        if (player.level().getMaxLocalRawBrightness(player.blockPosition()) < 4) {
            dAnxiety += DARK_ANXIETY;
        }
        if (hasHostileNearby(player)) {
            dAnxiety += HOSTILE_ANXIETY;
        } else {
            // 附近没有敌对生物：压力缓慢回落，且净效果为下降。
            dAnxiety -= NO_HOSTILE_RELIEF;
        }
        if (hasPetNearby(player)) {
            dAnxiety -= PET_RELIEF;
        }
        if (player.getHealth() < player.getMaxHealth() * 0.3F) {
            dAnxiety += LOW_HEALTH_ANXIETY;
            dMood -= LOW_HEALTH_MOOD;
        }

        // 四属性耦合（DESIGN.md §6.2）。
        if (anxiety > MindAttribute.ANXIETY.healthyMax()) {
            dMood -= COUPLING_ANXIETY_TO_MOOD;
            dSleep -= COUPLING_ANXIETY_TO_SLEEP;
        }
        if (sleep < MindAttribute.SLEEP.healthyMin()) {
            dMood -= COUPLING_SLEEP_TO_MOOD;
            dEnergy -= COUPLING_SLEEP_TO_ENERGY;
        }
        if (mood < MindAttribute.MOOD.healthyMin()) {
            dEnergy -= COUPLING_MOOD_TO_ENERGY;
        }
        if (energy > MindAttribute.ENERGY.healthyMax() && sleep < MindAttribute.SLEEP.healthyMin()) {
            dMood += MANIC_MOOD_GAIN;
        }

        // 焦虑：清醒时自然缓慢上升（所有玩家），且只在低于 25 时向上回拉，避免高焦虑被瞬间抹平；
        // 心境照旧向 0 回归。
        dAnxiety += ANXIETY_AWAKE_DRIFT;
        if (anxiety < MindData.DEFAULT.anxiety()) {
            dAnxiety += (MindData.DEFAULT.anxiety() - anxiety) * ANXIETY_REGRESSION;
        }
        dMood += (0.0F - mood) * MOOD_REGRESSION;

        // 抑郁的行为影响：久坐恶化 + 行为激活奖励（活动收益减半在事件入口处理）。
        if (isMddActive(player)) {
            UUID uuid = player.getUUID();
            Activity activity = ACTIVITY.getOrDefault(uuid, Activity.create(player));
            long now = player.level().getGameTime();
            long day = now / 24000L;
            Recent recent = RECENT.getOrDefault(uuid, Recent.empty());

            double dx = player.getX() - activity.lastX();
            double dz = player.getZ() - activity.lastZ();
            boolean moved = activity.initialized() && dx * dx + dz * dz > 0.09;
            int sedentary = moved ? 0 : activity.sedentarySeconds() + 1;
            if (sedentary >= SEDENTARY_SECONDS) {
                dMood -= SEDENTARY_MOOD;
                dEnergy -= SEDENTARY_ENERGY;
            }

            boolean behaving = activity.initialized() && (moved
                    || now - recent.mine() <= RECENT_ACTION_WINDOW
                    || now - recent.attack() <= RECENT_ACTION_WINDOW);
            int activeSeconds = behaving ? activity.activeSeconds() + 1 : 0;
            int rewards = activity.rewardDay() == day ? activity.rewardsToday() : 0;
            if (activeSeconds >= ACTIVITY_REWARD_SECONDS && rewards < ACTIVITY_REWARD_CAP) {
                dMood += ACTIVITY_REWARD_MOOD;
                activeSeconds = 0;
                rewards++;
            }
            ACTIVITY.put(uuid, new Activity(player.getX(), player.getZ(), true,
                    sedentary, activeSeconds, rewards, day));
        }

        add(player, dMood, dAnxiety, dEnergy, dSleep);
    }

    /** 当前生效的行为/环境因素位掩码，随同步 payload 发给客户端画工具提示。 */
    public static int factors(ServerPlayer player) {
        int mask = 0;
        Recent recent = RECENT.getOrDefault(player.getUUID(), Recent.empty());
        long now = player.level().getGameTime();

        if (isNight(player)) {
            mask |= MindFactor.NIGHT.bit();
        }
        if (player.level().getMaxLocalRawBrightness(player.blockPosition()) < 4) {
            mask |= MindFactor.DARKNESS.bit();
        }
        if (hasHostileNearby(player)) {
            mask |= MindFactor.HOSTILE.bit();
        } else {
            mask |= MindFactor.NO_HOSTILE.bit();
        }
        if (hasPetNearby(player)) {
            mask |= MindFactor.PET_NEARBY.bit();
        }
        if (now - recent.kill() <= RECENT_ACTION_WINDOW) {
            mask |= MindFactor.KILLED_HOSTILE.bit();
        }
        if (now - recent.hurt() <= RECENT_ACTION_WINDOW) {
            mask |= MindFactor.HURT.bit();
        }
        if (player.getHealth() < player.getMaxHealth() * 0.3F) {
            mask |= MindFactor.LOW_HEALTH.bit();
        }
        if (player.getFoodData().getFoodLevel() < 6) {
            mask |= MindFactor.HUNGRY.bit();
        }
        Activity activity = ACTIVITY.get(player.getUUID());
        if (activity != null && activity.sedentarySeconds() >= SEDENTARY_SECONDS) {
            mask |= MindFactor.SEDENTARY.bit();
        }
        if (player.isSprinting()) {
            mask |= MindFactor.SPRINTING.bit();
        }
        if (now - recent.mine() <= RECENT_ACTION_WINDOW) {
            mask |= MindFactor.MINING.bit();
        }
        if (now - recent.attack() <= RECENT_ACTION_WINDOW) {
            mask |= MindFactor.FIGHTING.bit();
        }
        if (now - recent.wake() <= SLEPT_WELL_WINDOW) {
            mask |= MindFactor.SLEPT_WELL.bit();
        }
        return mask;
    }

    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.level().getGameTime();
        Recent recent = RECENT.getOrDefault(player.getUUID(), Recent.empty());
        boolean applyPain = now - recent.hurt() > HURT_COOLDOWN_TICKS;
        RECENT.compute(player.getUUID(), (uuid, old) -> (old == null ? Recent.empty() : old).withHurt(now));
        if (!applyPain) {
            return;
        }
        float damage = event.getNewDamage();
        add(player,
                -Math.min(HURT_MOOD_CAP, HURT_MOOD + damage * HURT_MOOD_PER_DAMAGE),
                Math.min(HURT_ANXIETY_CAP, HURT_ANXIETY + damage * HURT_ANXIETY_PER_DAMAGE),
                0.0F, 0.0F);
    }

    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getTarget() instanceof Monster) {
            long now = player.level().getGameTime();
            RECENT.compute(player.getUUID(), (uuid, old) -> (old == null ? Recent.empty() : old).withAttack(now));
            add(player, 0.0F, ATTACK_ANXIETY, -ATTACK_ENERGY, 0.0F);
        } else {
            // 与友好生物（动物/村民/玩家）交战不提升压力，只消耗一点精力。
            add(player, 0.0F, 0.0F, -ATTACK_ENERGY, 0.0F);
        }
    }

    /** 击败敌对生物：每次降压 2 点，5 个游戏分钟内最多降压 20 点。 */
    public static void onMobKill(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Monster)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.level().getGameTime();
        RECENT.compute(player.getUUID(), (uuid, old) -> (old == null ? Recent.empty() : old).withKill(now));

        KillWindow window = KILLS.get(player.getUUID());
        if (window == null || now - window.start() >= KILL_WINDOW_TICKS) {
            window = new KillWindow(now, 0.0F);
        }
        float granted = Math.min(KILL_ANXIETY_RELIEF, KILL_RELIEF_CAP - window.used());
        if (granted <= 0.0F) {
            return;
        }
        KILLS.put(player.getUUID(), new KillWindow(window.start(), window.used() + granted));
        add(player, 0.0F, -granted, 0.0F, 0.0F);
    }

    public static void onBreakBlock(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.level().getGameTime();
        RECENT.compute(player.getUUID(), (uuid, old) -> (old == null ? Recent.empty() : old).withMine(now));
        add(player, 0.0F, 0.0F, -MINE_ENERGY, 0.0F);
    }

    public static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!event.getItem().has(DataComponents.FOOD)) {
            return;
        }
        // 抑郁时活动收益减半；快感缺失时进食的满足感再打对折。
        float scale = 1.0F;
        if (isMddActive(player)) {
            scale *= MDD_ACTIVITY_PENALTY;
        }
        if (SymptomManager.active(player).contains(Symptom.ANHEDONIA)) {
            scale *= ANHEDONIA_PENALTY;
        }
        add(player, EAT_MOOD * scale, -EAT_ANXIETY * scale, EAT_ENERGY * scale, 0.0F);
    }

    public static void onWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.level().getGameTime();
        RECENT.compute(player.getUUID(), (uuid, old) -> (old == null ? Recent.empty() : old).withWake(now));
        MindData data = player.getData(MindAttachments.MIND);
        boolean earlyWake = SymptomManager.active(player).contains(Symptom.EARLY_WAKE);
        float sleepRecovery = earlyWake ? 55.0F : WAKE_SLEEP;
        float energyGain = earlyWake ? WAKE_ENERGY * 0.5F : WAKE_ENERGY;
        player.setData(MindAttachments.MIND, new MindData(
                MindAttribute.MOOD.clamp(data.mood() + WAKE_MOOD),
                MindAttribute.ANXIETY.clamp(data.anxiety() - WAKE_ANXIETY),
                MindAttribute.ENERGY.clamp(data.energy() + energyGain),
                MindAttribute.SLEEP.clamp(Math.max(data.sleep(), sleepRecovery))));
    }

    /** 死亡惩罚：重生后心境下降、焦虑上升。 */
    public static void onDeathRespawn(ServerPlayer player) {
        add(player, -DEATH_MOOD, DEATH_ANXIETY, 0.0F, 0.0F);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        RECENT.remove(event.getEntity().getUUID());
        KILLS.remove(event.getEntity().getUUID());
        ACTIVITY.remove(event.getEntity().getUUID());
    }

    private static void add(ServerPlayer player, float mood, float anxiety, float energy, float sleep) {
        MindData data = player.getData(MindAttachments.MIND);
        player.setData(MindAttachments.MIND, new MindData(
                MindAttribute.MOOD.clamp(data.mood() + mood),
                MindAttribute.ANXIETY.clamp(data.anxiety() + anxiety),
                MindAttribute.ENERGY.clamp(data.energy() + energy),
                MindAttribute.SLEEP.clamp(data.sleep() + sleep)));
    }

    private static boolean isNight(ServerPlayer player) {
        long time = player.level().getDayTime() % 24000L;
        return time >= 13000L && time < 23000L;
    }

    private static boolean isMddActive(ServerPlayer player) {
        return DiseaseTicker.state(player, DiseaseId.MDD).load() >= MDD_ACTIVE_THRESHOLD;
    }

    private static boolean hasHostileNearby(ServerPlayer player) {
        return !player.level().getEntitiesOfClass(Monster.class,
                player.getBoundingBox().inflate(16.0)).isEmpty();
    }

    private static boolean hasPetNearby(ServerPlayer player) {
        if (!player.level().getEntitiesOfClass(Cat.class, player.getBoundingBox().inflate(8.0)).isEmpty()) {
            return true;
        }
        return !player.level().getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(8.0)).isEmpty();
    }
}
