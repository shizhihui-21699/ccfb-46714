package com.forestfarm.timber.scaling;

import com.forestfarm.timber.model.GradedDimensions;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 检尺径确定与进级（GB/T 144-2003 第 4.7/4.8 条、GB/T 144 修订征求意见稿 4.3）。
 *
 * <ol>
 *   <li>小头断面通过中心先量去皮短径 d1，再通过短径中心垂直量长径 d2
 *       （直径一律扣除树皮、树腿和肥大部分）；</li>
 *   <li>长短径之差 ≥ 2.0cm：以 (d1+d2)/2 作为进舍前直径；差 &lt; 2.0cm：以短径为准；</li>
 *   <li>进级：进舍前直径 &lt; 14cm 按 1cm 进级，小数部分足 0.5cm 进 1cm、不足舍去
 *       （即四舍五入到整厘米，13.5cm 进为 14cm）；</li>
 *   <li>进舍前直径 ≥ 14cm 按 2cm 进级，2cm 单位内尾数足 1cm 进一级、不足舍去
 *       （即进到偶数径级，阈值在奇数厘米：15.0→16、14.9→14）。</li>
 * </ol>
 * 全部用 {@link BigDecimal} 比较与舍入，避免 13.5/15.0 等边界的浮点误差。
 */
public final class DiameterGrader {

    /** 长短径取平均的差值界限（cm）：差自 2cm 以上取平均。 */
    public static final double AVERAGE_DIFFERENCE_CM = 2.0;

    /** 1cm 进级与 2cm 进级的分界（cm）；标准明确直径 13.5cm 可进为 14cm。 */
    public static final double TWO_CM_GRADE_THRESHOLD = 14.0;

    public GradedDimensions grade(double shortCm, Double longCmNullable) {
        if (shortCm <= 0 || Double.isNaN(shortCm) || Double.isInfinite(shortCm)) {
            throw new IllegalArgumentException("小头去皮短径必须为正数(cm)，实际: " + shortCm);
        }
        double shortRaw = shortCm;
        double longRaw = longCmNullable == null ? shortCm : longCmNullable;
        if (longRaw <= 0 || Double.isNaN(longRaw) || Double.isInfinite(longRaw)) {
            throw new IllegalArgumentException("长径必须为正数(cm)，实际: " + longRaw);
        }
        // 防御：上报顺序颠倒时归一化为短径/长径
        double d1 = Math.min(shortRaw, longRaw);
        double d2 = Math.max(shortRaw, longRaw);
        double diff = BigDecimal.valueOf(d2).subtract(BigDecimal.valueOf(d1))
                .setScale(3, RoundingMode.HALF_UP).doubleValue();

        GradedDimensions.Basis basis;
        BigDecimal preGrade;
        if (diff >= AVERAGE_DIFFERENCE_CM - 1e-9) {
            basis = GradedDimensions.Basis.AVERAGE;
            preGrade = BigDecimal.valueOf(d1).add(BigDecimal.valueOf(d2))
                    .divide(BigDecimal.valueOf(2), 6, RoundingMode.HALF_UP);
        } else {
            basis = GradedDimensions.Basis.SHORT;
            preGrade = BigDecimal.valueOf(d1);
        }

        int scalingD = gradeToLevel(preGrade);
        return new GradedDimensions(
                round3(d1), round3(d2), round3(diff),
                basis, round3(preGrade.doubleValue()), scalingD,
                Double.NaN, Double.NaN, Double.NaN, Double.NaN);
    }

    /**
     * 进舍到检尺径（整数 cm）。包级可见以便单测直接验证边界。
     */
    static int gradeToLevel(BigDecimal preGradeCm) {
        if (preGradeCm.signum() <= 0) {
            throw new IllegalArgumentException("进舍前直径必须为正数: " + preGradeCm);
        }
        if (preGradeCm.compareTo(BigDecimal.valueOf(TWO_CM_GRADE_THRESHOLD)) < 0) {
            // 1cm 进级：足 0.5 进、不足 0.5 舍（HALF_UP）
            return preGradeCm.setScale(0, RoundingMode.HALF_UP).intValueExact();
        }
        // 2cm 进级：D = 2 × floor(d/2 + 0.5)，奇数厘米为进位阈值
        BigDecimal half = preGradeCm.divide(BigDecimal.valueOf(2), 8, RoundingMode.HALF_UP);
        int levelIndex = half.add(BigDecimal.valueOf(0.5))
                .setScale(0, RoundingMode.FLOOR)
                .intValueExact();
        return levelIndex * 2;
    }

    private static double round3(double v) {
        return BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }
}
