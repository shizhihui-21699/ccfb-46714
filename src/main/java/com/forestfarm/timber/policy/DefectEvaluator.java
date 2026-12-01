package com.forestfarm.timber.policy;

import com.forestfarm.timber.model.DefectReport;
import com.forestfarm.timber.model.DefectAssessment;
import com.forestfarm.timber.model.DefectDecision;
import com.forestfarm.timber.model.Deduction;
import com.forestfarm.timber.model.Grade;

import java.util.ArrayList;
import java.util.List;

/**
 * 缺陷评定：把检尺员上报的弯曲/腐朽尺寸折算为百分率，按 {@link DefectPolicy}
 * 的限度阶梯定等级，执行多缺陷取最差、心边腐并发再降等，以及可选的腐朽面积扣尺。
 *
 * <p>所有缺陷百分率均以<b>进级后的检尺径 D</b> 为分母（GB/T 143/144 口径）；
 * 尺寸截位按 GB/T 144 第 5.1.4 条：弯曲拱高/内曲水平长量至厘米、不足 1cm 舍去，
 * 腐朽直径/深度量至毫米、不足 1mm 舍去。
 */
public final class DefectEvaluator {

    public DefectDecision evaluate(DefectReport report, int scalingDiameterCm, DefectPolicy policy) {
        List<DefectAssessment> assessments = new ArrayList<>();
        List<String> trail = new ArrayList<>();

        Grade worst = Grade.G1;
        String drivingDefect = null;

        Grade heartGrade = null;
        Grade edgeGrade = null;
        double heartRotDiameterCm = 0.0;

        if (report != null && report.hasBend()) {
            double archCm = truncateToCm(report.archCm());
            double innerCm = truncateToCm(report.innerLengthCm());
            if (archCm > 0 && innerCm > 0) {
                double percent = archCm / innerCm * 100.0;
                DefectPolicy.Band band = policy.matchedBand(policy.bend, percent);
                Grade g = band.gradeEnum();
                assessments.add(new DefectAssessment(
                        "弯曲", policy.bend.metric(), round2(percent), g,
                        "弯曲率 " + fmt(percent) + "%，限度档 ≤" + band.upToPercent()
                                + "% → " + g.label()));
                if (g.rank() > worst.rank()) {
                    worst = g;
                    drivingDefect = "弯曲";
                }
            }
        }

        if (report != null && report.hasHeartRot()) {
            double rotDia = truncateToMmCm(report.heartRotDiameterCm());
            if (rotDia > 0) {
                heartRotDiameterCm = rotDia;
                double percent = rotDia / scalingDiameterCm * 100.0;
                DefectPolicy.Band band = policy.matchedBand(policy.heartRot, percent);
                heartGrade = band.gradeEnum();
                assessments.add(new DefectAssessment(
                        "心材腐朽", policy.heartRot.metric(), round2(percent), heartGrade,
                        "心腐直径 " + fmt(rotDia) + "cm / 检尺径 " + scalingDiameterCm
                                + "cm = " + fmt(percent) + "%，限度档 ≤" + band.upToPercent()
                                + "% → " + heartGrade.label()));
                if (heartGrade.rank() > worst.rank()) {
                    worst = heartGrade;
                    drivingDefect = "心材腐朽";
                }
            }
        }

        if (report != null && report.hasEdgeRot()) {
            double depth = truncateToMmCm(report.edgeRotDepthCm());
            boolean halfArc = Boolean.TRUE.equals(report.edgeArcHalf());
            if (halfArc) {
                depth /= 2.0;
            }
            if (depth > 0) {
                double percent = depth / scalingDiameterCm * 100.0;
                DefectPolicy.Band band = policy.matchedBand(policy.edgeRot, percent);
                edgeGrade = band.gradeEnum();
                String arcNote = halfArc ? "（弧长≤半周长，深度折半计）" : "";
                assessments.add(new DefectAssessment(
                        "边材腐朽", policy.edgeRot.metric(), round2(percent), edgeGrade,
                        "边腐深度 " + fmt(report.edgeRotDepthCm()) + "cm" + arcNote
                                + " / 检尺径 " + scalingDiameterCm + "cm = " + fmt(percent)
                                + "%，限度档 ≤" + band.upToPercent() + "% → " + edgeGrade.label()));
                if (edgeGrade.rank() > worst.rank()) {
                    worst = edgeGrade;
                    drivingDefect = "边材腐朽";
                }
            }
        }

        // 心材腐朽与边材腐朽并发的加严规则（GB/T 144：同属二等限度降三等，同属三等降次加工）
        if (policy.combineHeartAndEdgeRotDowngrade
                && heartGrade != null && edgeGrade != null
                && heartGrade == edgeGrade
                && (heartGrade == Grade.G2 || heartGrade == Grade.G3)) {
            Grade combined = heartGrade.downgradeOne();
            trail.add("同一断面心材腐朽与边材腐朽同属" + heartGrade.label()
                    + "限度，按 GB/T 144 第5.8.2条再降一等：" + heartGrade.label()
                    + " → " + combined.label());
            if (combined.rank() > worst.rank()) {
                worst = combined;
                drivingDefect = "心材腐朽+边材腐朽并发";
            }
        }

        if (assessments.isEmpty()) {
            trail.add("未上报弯曲/腐朽有效检量值，等级按本次录入缺陷评定为一等；"
                    + "节子、裂纹、虫眼等其他缺陷未在本服务录入范围，如存在应按 GB/T 143 另行评定");
            return new DefectDecision(Grade.G1, "无上报缺陷",
                    assessments, trail, List.of(), 0.0);
        }

        List<Deduction> deductions = new ArrayList<>();
        double rate = 0.0;
        if (policy.applyRotAreaDeduction && heartRotDiameterCm > 0) {
            double areaRate = Math.pow(heartRotDiameterCm / scalingDiameterCm, 2.0);
            double capped = Math.min(areaRate, policy.maxDeductionRate);
            deductions.add(new Deduction(
                    "心腐扣尺",
                    "(心腐调整圆直径/检尺径)^2，按腐朽断面面积占比近似扣减材积",
                    round4(capped)));
            rate += capped;
            trail.add("启用扣尺口径：心腐面积占比 " + fmt(areaRate * 100)
                    + "%，扣减比例 " + fmt(capped * 100) + "%");
        }
        rate = Math.min(rate, policy.maxDeductionRate);

        trail.add("多缺陷评定按 GB/T 144「以降等最低的一种缺陷为准」，最终等级：" + worst.label());
        return new DefectDecision(worst, drivingDefect == null ? "综合缺陷" : drivingDefect,
                assessments, trail, deductions, round4(rate));
    }

    /** 长度类尺寸量至厘米，不足 1cm 舍去（向下取整到整数 cm）。 */
    private static double truncateToCm(double cm) {
        return Math.floor(cm + 1e-9);
    }

    /** 直径/深度类尺寸量至毫米，不足 1mm 舍去（向下取整到 0.1cm）。 */
    private static double truncateToMmCm(double cm) {
        return Math.floor(cm * 10.0 + 1e-9) / 10.0;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
