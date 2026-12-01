package com.forestfarm.timber.scaling;

import com.forestfarm.timber.model.DefectDecision;
import com.forestfarm.timber.model.GradedDimensions;
import com.forestfarm.timber.model.LogReport;
import com.forestfarm.timber.model.ScaledLog;
import com.forestfarm.timber.model.SpeciesCatalog;
import com.forestfarm.timber.policy.DefectEvaluator;
import com.forestfarm.timber.policy.DefectPolicy;

import java.util.ArrayList;
import java.util.List;

/**
 * 单根原木检尺编排：尺寸进级 → 材积计算 → 缺陷评定 → 结算材积，
 * 输出不带价格的 {@link ScaledLog}（计价由 ManifestService 用价格本补充）。
 */
public final class ScalingEngine {

    /** 表外组合处置策略（题设授权按行业做法确定，见 README「表外处理策略」）。 */
    public enum OutOfRangePolicy {
        /** 默认：登记为待人工处理异常，不进入码单汇总。 */
        MANUAL_REVIEW,
        /** 直接剔除，仅出现在异常清单。 */
        EXCLUDE,
        /** 仍按最接近的官方分段公式外推计算，结果带显著告警（供合同约定时使用）。 */
        USE_FORMULA
    }

    private final DiameterGrader diameterGrader = new DiameterGrader();
    private final LengthGrader lengthGrader = new LengthGrader();
    private final VolumeCalculator volumeCalculator = new VolumeCalculator();
    private final DefectEvaluator defectEvaluator = new DefectEvaluator();

    public ScaledLog scale(LogReport report, DefectPolicy policy, OutOfRangePolicy outOfRange) {
        if (report == null) {
            throw new IllegalArgumentException("上报记录为空");
        }
        List<String> warnings = new ArrayList<>();

        GradedDimensions diameterPart = diameterGrader.grade(
                report.shortDiameterCm(), report.longDiameterCm());
        GradedDimensions dimensions = lengthGrader.grade(report.lengthM(), diameterPart);

        int d = dimensions.scalingDiameterCm();
        double l = dimensions.scalingLengthM();

        VolumeResult volume = volumeCalculator.calculate(d, l);
        boolean included = true;
        if (!volume.scalable()) {
            if (outOfRange == OutOfRangePolicy.USE_FORMULA) {
                volume = volumeCalculator.calculateForced(d, l);
                warnings.add(volume.reason());
            } else {
                included = false;
                warnings.add(volume.reason());
            }
        }

        DefectDecision defect = defectEvaluator.evaluate(report.defects(), d, policy);

        double gross = volume.scalable() ? volume.volumeM3() : 0.0;
        double rate = defect.deductionRate();
        double settle = gross * (1.0 - rate);

        if (report.speciesCode() == null || report.speciesCode().isBlank()) {
            warnings.add("未填报树种代码，计价只能走全场默认价或挂起");
        }
        if (report.note() != null && !report.note().isBlank()) {
            warnings.add("检尺员备注：" + report.note());
        }

        return new ScaledLog(
                report,
                SpeciesCatalog.nameOf(report.speciesCode()),
                SpeciesCatalog.groupOf(report.speciesCode()),
                dimensions,
                volume,
                defect,
                gross,
                rate,
                settle,
                defect.finalGrade(),
                null, null, null,
                warnings,
                included);
    }
}
