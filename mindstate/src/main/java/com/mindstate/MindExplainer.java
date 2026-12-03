package com.mindstate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * 属性变化原因解释器（双端共用，纯函数）。
 *
 * <p>两类原因：服务端检测到的行为/环境因素（{@link MindFactor}），以及由四属性当前值
 * 推出的耦合规则（DESIGN.md §6.2）。事件、药物与病情的影响会在后续切片里追加。
 */
public final class MindExplainer {
    /** 一条原因：文本 + 它让目标属性上升还是下降。 */
    public record Reason(Component text, boolean rising) {}

    /** 某个属性当前生效的原因，按来源分组。 */
    public record Explanation(List<Reason> environment, List<Reason> coupling) {
        public boolean isEmpty() {
            return environment.isEmpty() && coupling.isEmpty();
        }
    }

    private MindExplainer() {}

    public static Explanation explain(MindAttribute target, MindData data, int factors) {
        List<Reason> environment = new ArrayList<>();
        for (MindFactor factor : MindFactor.values()) {
            if ((factors & factor.bit()) != 0 && factor.affects(target)) {
                environment.add(new Reason(Component.translatable(factor.translationKey()),
                        factor.rising(target)));
            }
        }

        List<Reason> coupling = new ArrayList<>();
        boolean sleepLow = data.sleep() < MindAttribute.SLEEP.healthyMin();
        boolean anxietyHigh = data.anxiety() > MindAttribute.ANXIETY.healthyMax();
        boolean energyLow = data.energy() < MindAttribute.ENERGY.healthyMin();
        boolean energyHigh = data.energy() > MindAttribute.ENERGY.healthyMax();
        boolean moodLow = data.mood() < MindAttribute.MOOD.healthyMin();

        switch (target) {
            case MOOD -> {
                if (sleepLow) {
                    coupling.add(falling("factor.mindstate.sleep_low"));
                }
                if (anxietyHigh) {
                    coupling.add(falling("factor.mindstate.anxiety_high"));
                }
                if (energyLow) {
                    coupling.add(falling("factor.mindstate.energy_low"));
                }
                if (energyHigh && sleepLow) {
                    coupling.add(rising("factor.mindstate.manic_spiral"));
                }
            }
            case ANXIETY -> {
                if (sleepLow) {
                    coupling.add(rising("factor.mindstate.sleep_low"));
                }
            }
            case ENERGY -> {
                if (sleepLow) {
                    coupling.add(falling("factor.mindstate.sleep_low"));
                }
                if (moodLow) {
                    coupling.add(falling("factor.mindstate.mood_low"));
                }
            }
            case SLEEP -> {
                if (anxietyHigh) {
                    coupling.add(falling("factor.mindstate.anxiety_high"));
                }
            }
        }

        return new Explanation(List.copyOf(environment), List.copyOf(coupling));
    }

    private static Reason rising(String key) {
        return new Reason(Component.translatable(key), true);
    }

    private static Reason falling(String key) {
        return new Reason(Component.translatable(key), false);
    }
}
