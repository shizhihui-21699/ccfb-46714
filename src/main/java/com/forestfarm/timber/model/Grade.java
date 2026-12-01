package com.forestfarm.timber.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 原木等级。等级阶梯依据 GB/T 143-2006《锯切用原木》表 1 的缺陷允许限度：
 * 一等 / 二等 / 三等 / 等外（超过三等限度，对应 LY/T 1369《次加工原木》口径）。
 * JSON 序列化直接使用中文等级名（{@code "三等"}），反序列化兼容中文名与枚举名（{@code G3}）。
 */
public enum Grade {
    G1("一等", 1),
    G2("二等", 2),
    G3("三等", 3),
    OUT("等外", 4);

    private final String label;
    private final int rank;

    Grade(String label, int rank) {
        this.label = label;
        this.rank = rank;
    }

    @JsonValue
    public String label() {
        return label;
    }

    public int rank() {
        return rank;
    }

    /** 按中文等级名解析（配置文件与码单使用中文键）。 */
    @JsonCreator
    public static Grade fromLabel(String text) {
        if (text == null) {
            throw new IllegalArgumentException("等级为空");
        }
        String t = text.trim();
        for (Grade g : values()) {
            if (g.label.equals(t) || g.name().equalsIgnoreCase(t)) {
                return g;
            }
        }
        throw new IllegalArgumentException("未知等级: " + text);
    }

    /** 返回两者中更低（更差）的等级。 */
    public Grade worse(Grade other) {
        return this.rank >= other.rank ? this : other;
    }

    /** 降一级；已是等外则保持等外。 */
    public Grade downgradeOne() {
        return switch (this) {
            case G1 -> G2;
            case G2 -> G3;
            case G3, OUT -> OUT;
        };
    }
}
