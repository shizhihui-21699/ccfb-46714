package com.forestfarm.timber.scaling;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 原木材积计算（GB/T 4814-2013 四段公式）。
 *
 * <p>分级后的检尺径 D（cm，整数径级）与检尺长 L（m，长级值）按标准分段选公式，
 * 计算结果按标准修约：D 4~7cm 保留四位小数，D≥8cm 保留三位（四舍五入）。
 * 本实现的公式与分段已经标准扫描表格值逐格核对（见 src/test 数据驱动测试与
 * data/gbt4814-verified-cells.csv）。
 *
 * <p>注意：入参必须是<b>进级后</b>的检尺值；原始读数应先经
 * {@link DiameterGrader} / {@link LengthGrader} 处理。
 */
public final class VolumeCalculator {

    /** 标准查定范围。 */
    public static final int D_MIN = 4;
    public static final int D_MAX = 120;
    public static final double L_MIN = 0.5;
    public static final double L_MAX = 20.0;

    /** 按标准分段严格计算；组合不在查定范围/分段约束内时返回不可算结果。 */
    public VolumeResult calculate(int dCm, double lM) {
        VolumeBranch branch = route(dCm, lM);
        if (branch == null) {
            return VolumeResult.outOfRange(rangeReason(dCm, lM));
        }
        double raw = rawVolume(branch, dCm, lM);
        int decimals = VolumeBranch.decimalsFor(dCm);
        double rounded = round(raw, decimals);
        return new VolumeResult(true, branch, raw, rounded, decimals,
                "GB/T 4814-2013 " + branch.displayName() + "公式（表1数值口径）",
                null);
    }

    /**
     * 超范围处置策略为「仍按最接近的分段公式计算」时使用：
     * 不做分段边界拦截，但在结果中明确标注为外推参考，不计入法定表内口径。
     */
    public VolumeResult calculateForced(int dCm, double lM) {
        VolumeBranch branch = route(dCm, lM);
        if (branch == null) {
            // 依据长度就近选公式：L<2 用短原木式，L>10 用长原木式，其余按径级选主/小径式
            if (lM < 2.0) {
                branch = VolumeBranch.SHORT;
            } else if (lM > 10.0) {
                branch = VolumeBranch.LONG;
            } else {
                branch = dCm < 14 ? VolumeBranch.SMALL : VolumeBranch.LARGE;
            }
        }
        double raw = rawVolume(branch, dCm, lM);
        int decimals = VolumeBranch.decimalsFor(Math.max(dCm, 8));
        double rounded = round(raw, decimals);
        return new VolumeResult(true, branch, raw, rounded, decimals,
                "GB/T 4814-2013 公式外推参考（超出标准查定范围，需人工/合同确认）",
                "组合 D=" + dCm + "cm, L=" + lM + "m 不在 GB/T 4814-2013 表内，按 "
                        + branch.displayName() + "公式外推，仅供参考");
    }

    /** 四段分流，边界与标准/主流实现一致。 */
    public static VolumeBranch route(int d, double l) {
        if (l >= 0.5 && l <= 1.9 && d >= 8 && d <= 120) {
            return VolumeBranch.SHORT;
        }
        if (l >= 2.0 && l <= 10.0 && d >= 4 && d <= 13) {
            return VolumeBranch.SMALL;
        }
        if (l >= 2.0 && l <= 10.0 && d >= 14 && d <= 120) {
            return VolumeBranch.LARGE;
        }
        if (l >= 10.2 && l <= 20.0 && d >= 14 && d <= 120) {
            return VolumeBranch.LONG;
        }
        return null;
    }

    private static double rawVolume(VolumeBranch b, int d, double l) {
        return switch (b) {
            case SMALL -> 0.7854 * l * Math.pow(d + 0.45 * l + 0.2, 2) / 10000.0;
            case LARGE -> {
                double inner = d + 0.5 * l + 0.005 * l * l
                        + 0.000125 * l * Math.pow(14 - l, 2) * (d - 10);
                yield 0.7854 * l * inner * inner / 10000.0;
            }
            case SHORT, LONG -> 0.8 * l * Math.pow(d + 0.5 * l, 2) / 10000.0;
        };
    }

    private static double round(double value, int decimals) {
        BigDecimal bd = BigDecimal.valueOf(value)
                .setScale(decimals, RoundingMode.HALF_UP);
        return bd.doubleValue();
    }

    private static String rangeReason(int d, double l) {
        StringBuilder sb = new StringBuilder();
        if (d < D_MIN || d > D_MAX) {
            sb.append("检尺径 D=").append(d).append("cm 超出标准径级范围 4~120cm；");
        }
        if (l < L_MIN || l > L_MAX) {
            sb.append("检尺长 L=").append(l).append("m 超出标准长度范围 0.5~20.0m；");
        }
        if (l >= 0.5 && l <= 1.9 && d < 8) {
            sb.append("短原木段要求 D≥8cm（D=").append(d).append("）；");
        }
        if (l > 1.9 && l < 2.0) {
            sb.append("长度 ").append(l).append("m 处于短原木(≤1.9)与常规原木(≥2.0)之间的空档；");
        }
        if (l > 10.0 && l < 10.2) {
            sb.append("长度 ").append(l).append("m 处于常规原木(≤10.0)与长原木(≥10.2)之间的空档；");
        }
        if ((l >= 10.2 && l <= 20.0) && d < 14) {
            sb.append("长原木段要求 D≥14cm（D=").append(d).append("）；");
        }
        if (sb.length() == 0) {
            sb.append("分级组合不在 GB/T 4814-2013 四段公式的查定区间内");
        }
        return sb.toString();
    }
}
