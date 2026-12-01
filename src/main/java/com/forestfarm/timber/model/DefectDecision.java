package com.forestfarm.timber.model;

import java.util.List;

/**
 * 一根原木的缺陷综合评定结论。
 *
 * <p>按 GB/T 144 评定原则：两种以上缺陷时以降等最低（最差）的一种为准；
 * 同一断面心腐与边腐同属二等限度再降一等、同属三等限度降为次加工（等外）。
 *
 * @param finalGrade     最终等级（用于分树种、分等级计价）
 * @param drivingDefect  决定最终等级的缺陷
 * @param assessments    各缺陷单项评定
 * @param downgradeTrail 降等/合并处理轨迹（码单与审计用）
 * @param deductions     扣尺项（默认政策为空；启用扣尺口径时含腐朽面积扣减）
 * @param deductionRate  扣尺比例合计（已封顶）
 */
public record DefectDecision(
        Grade finalGrade,
        String drivingDefect,
        List<DefectAssessment> assessments,
        List<String> downgradeTrail,
        List<Deduction> deductions,
        double deductionRate) {
}
