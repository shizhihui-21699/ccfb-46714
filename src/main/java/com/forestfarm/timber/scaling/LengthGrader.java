package com.forestfarm.timber.scaling;

import com.forestfarm.timber.model.GradedDimensions;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 检尺长进级（本林场采用口径，与 GB/T 144「材长量至厘米，不足 1cm 舍去」及
 * GB/T 4814 表 1 的 0.2m 列距一致）：
 *
 * <ol>
 *   <li>材长以米上报，先量至厘米、不足 1cm 的尾数舍去；</li>
 *   <li>按 0.2m（20cm）一个长级向下进级，进级后剩下的尾数一律舍掉（只舍不进），
 *       例如 4.17m → 检尺长 4.0m（舍 0.17m），3.99m → 3.8m。</li>
 * </ol>
 *
 * <p>说明：GB/T 144 另规定原木产品标准的长级负公差内可保留原检尺长，
 * 本服务按题设「尾数舍掉」的本场规则实现为截断进级；步长可通过构造参数调整。
 */
public final class LengthGrader {

    public static final double DEFAULT_STEP_METERS = 0.2;

    private final BigDecimal stepMeters;
    private final long stepCm;

    public LengthGrader() {
        this(DEFAULT_STEP_METERS);
    }

    public LengthGrader(double stepMeters) {
        if (stepMeters <= 0) {
            throw new IllegalArgumentException("长级步长必须为正数: " + stepMeters);
        }
        this.stepMeters = BigDecimal.valueOf(stepMeters);
        this.stepCm = this.stepMeters.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /**
     * 把材长（m）分级并回填到 {@link GradedDimensions} 的长度字段
     * （径级字段已由 {@link DiameterGrader} 填好，这里返回补齐后的记录）。
     */
    public GradedDimensions grade(double lengthM, GradedDimensions diameterPart) {
        if (lengthM <= 0 || Double.isNaN(lengthM) || Double.isInfinite(lengthM)) {
            throw new IllegalArgumentException("材长必须为正数(m)，实际: " + lengthM);
        }
        // 1) 量至厘米，不足 1cm 舍去
        BigDecimal cmExact = BigDecimal.valueOf(lengthM).multiply(BigDecimal.valueOf(100));
        long measuredCm = cmExact.setScale(0, RoundingMode.DOWN).longValueExact();
        double lengthCmTruncatedM = BigDecimal.valueOf(measuredCm)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();

        // 2) 按长级步长向下进级，尾数舍掉
        long gradeCm = (measuredCm / stepCm) * stepCm;
        double scalingLengthM = BigDecimal.valueOf(gradeCm)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();
        double tailM = BigDecimal.valueOf(measuredCm - gradeCm)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();

        return new GradedDimensions(
                diameterPart.measuredShortCm(),
                diameterPart.measuredLongCm(),
                diameterPart.rawDifferenceCm(),
                diameterPart.basis(),
                diameterPart.preGradeDiameterCm(),
                diameterPart.scalingDiameterCm(),
                BigDecimal.valueOf(lengthM).setScale(3, RoundingMode.HALF_UP).doubleValue(),
                lengthCmTruncatedM,
                scalingLengthM,
                tailM);
    }

    public double stepMeters() {
        return stepMeters.doubleValue();
    }
}
