package com.mindstate;

/**
 * 四个状态属性（纯数据枚举，双端共用）。
 *
 * <p>数值范围、健康带与颜色都写死在这里，客户端 HUD 与服务端命令共用同一份定义，
 * 避免两边各写一套导致显示与实际不一致。
 */
public enum MindAttribute {
    MOOD("mood", -100.0F, 100.0F, -15.0F, 25.0F, 0xFF4FC3F7),
    ANXIETY("anxiety", 0.0F, 100.0F, 10.0F, 40.0F, 0xFFFF8A65),
    ENERGY("energy", 0.0F, 100.0F, 35.0F, 70.0F, 0xFFFFD54F),
    SLEEP("sleep", 0.0F, 100.0F, 55.0F, 85.0F, 0xFF9575CD);

    private final String id;
    private final float min;
    private final float max;
    private final float healthyMin;
    private final float healthyMax;
    private final int color;

    MindAttribute(String id, float min, float max, float healthyMin, float healthyMax, int color) {
        this.id = id;
        this.min = min;
        this.max = max;
        this.healthyMin = healthyMin;
        this.healthyMax = healthyMax;
        this.color = color;
    }

    public String id() {
        return id;
    }

    public float min() {
        return min;
    }

    public float max() {
        return max;
    }

    public float healthyMin() {
        return healthyMin;
    }

    public float healthyMax() {
        return healthyMax;
    }

    public int color() {
        return color;
    }

    public String translationKey() {
        return "attribute.mindstate." + id;
    }

    /** 属性值在自身量程内的百分比（0~100）：心境 -100~100 对应 0%~100%。 */
    public float percent(float value) {
        float percent = (value - min) / (max - min) * 100.0F;
        return Math.max(0.0F, Math.min(100.0F, percent));
    }

    /** 是否落在健康带内；HUD 用它决定百分比文字是否标红。 */
    public boolean inHealthyBand(float value) {
        return value >= healthyMin && value <= healthyMax;
    }

    public float clamp(float value) {
        return Math.max(min, Math.min(max, value));
    }

    /** 按 id 查找，找不到返回 null（命令层转成语法错误）。 */
    public static MindAttribute byId(String id) {
        for (MindAttribute attribute : values()) {
            if (attribute.id.equals(id)) {
                return attribute;
            }
        }
        return null;
    }
}
