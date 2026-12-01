package com.forestfarm.timber.policy;

import com.forestfarm.timber.model.DefectReport;
import com.forestfarm.timber.model.DefectDecision;
import com.forestfarm.timber.model.Grade;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefectEvaluatorTest {

    private final DefectEvaluator evaluator = new DefectEvaluator();
    private final DefectPolicy policy = DefectPolicy.standard();

    private DefectReport defects(Double arch, Double inner, Double heart, Double edge, Boolean halfArc) {
        return new DefectReport(arch, inner, heart, edge, halfArc);
    }

    @Test
    void bendLadderBoundaries() {
        assertEquals(Grade.G1, evaluator.evaluate(defects(6.0, 400.0, null, null, null), 20, policy).finalGrade()); // 1.5%
        assertEquals(Grade.G2, evaluator.evaluate(defects(12.0, 400.0, null, null, null), 20, policy).finalGrade()); // 3.0%
        assertEquals(Grade.G3, evaluator.evaluate(defects(24.0, 400.0, null, null, null), 20, policy).finalGrade()); // 6.0%
        assertEquals(Grade.OUT, evaluator.evaluate(defects(25.0, 400.0, null, null, null), 20, policy).finalGrade()); // 6.25%
    }

    @Test
    void heartRotLadderSmallEnd() {
        // 小头一等不允许心腐：任何 >0 心腐至少二等
        assertEquals(Grade.G2, evaluator.evaluate(defects(null, null, 1.0, null, null), 20, policy).finalGrade()); // 5%
        assertEquals(Grade.G2, evaluator.evaluate(defects(null, null, 8.0, null, null), 20, policy).finalGrade()); // 40% 卡界
        assertEquals(Grade.G3, evaluator.evaluate(defects(null, null, 12.0, null, null), 20, policy).finalGrade()); // 60% 卡界
        assertEquals(Grade.OUT, evaluator.evaluate(defects(null, null, 13.0, null, null), 20, policy).finalGrade()); // 65%
        assertEquals(Grade.G1, evaluator.evaluate(null, 20, policy).finalGrade());
    }

    @Test
    void edgeRotHalfArcRule() {
        // 深度 4.2cm / D42 = 10% 卡二等；弧长≤半周长折半后 5% 仍二等
        assertEquals(Grade.G2, evaluator.evaluate(defects(null, null, null, 4.2, false), 42, policy).finalGrade());
        assertEquals(Grade.G2, evaluator.evaluate(defects(null, null, null, 4.2, true), 42, policy).finalGrade());
        // 折半后 20% 临界：深度 8.4 折半 4.2 → 10% 二等
        assertEquals(Grade.G2, evaluator.evaluate(defects(null, null, null, 8.4, true), 42, policy).finalGrade());
    }

    @Test
    void combinedHeartAndEdgeBothSecondDowngradesToThird() {
        // D=30：心腐 12cm → 40% 二等；边腐 3cm → 10% 二等；并发再降一等 → 三等
        DefectDecision d = evaluator.evaluate(defects(null, null, 12.0, 3.0, null), 30, policy);
        assertEquals(Grade.G3, d.finalGrade());
        assertTrue(d.downgradeTrail().stream().anyMatch(t -> t.contains("再降一等")));
    }

    @Test
    void combinedHeartAndEdgeBothThirdDowngradesToOut() {
        DefectDecision d = evaluator.evaluate(defects(null, null, 12.0, 4.0, null), 20, policy);
        // 心腐 60%=三等；边腐 20%=三等 → 并发降为等外（次加工）
        assertEquals(Grade.OUT, d.finalGrade());
    }

    @Test
    void worstDefectWins() {
        // 弯曲三等（24/400=6%），心腐二等（2/20=10%）→ 最终三等
        DefectDecision d = evaluator.evaluate(defects(24.0, 400.0, 2.0, null, null), 20, policy);
        assertEquals(Grade.G3, d.finalGrade());
        assertEquals("弯曲", d.drivingDefect());
    }

    @Test
    void deductionPolicyAppliesRotAreaRate() {
        DefectDecision d = evaluator.evaluate(defects(null, null, 8.8, null, null), 22, DefectPolicy.deduction());
        // (8.8/22)^2 = 0.16
        assertEquals(0.16, d.deductionRate(), 1e-9);
        assertEquals(1, d.deductions().size());
        assertEquals("心腐扣尺", d.deductions().get(0).reason());

        // 默认降等策略不扣材积
        DefectDecision plain = evaluator.evaluate(defects(null, null, 8.8, null, null), 22, policy);
        assertEquals(0.0, plain.deductionRate(), 1e-9);
        assertTrue(plain.deductions().isEmpty());
    }

    @Test
    void measurementTruncationToCentimeter() {
        // 弯曲拱高 0.9cm 量至厘米不足 1cm 舍去 → 无有效弯曲项
        DefectDecision d = evaluator.evaluate(defects(0.9, 100.0, null, null, null), 20, policy);
        assertEquals(Grade.G1, d.finalGrade());
        assertEquals(0, d.assessments().size());
    }

    @Test
    void customPolicyBandsAreUsed() {
        DefectPolicy custom = DefectPolicy.standard();
        custom.bend = new DefectPolicy.BandRule("自定义", List.of(
                new DefectPolicy.Band(100.0, Grade.G1.label()))); // 本场约定弯曲一律一等
        assertEquals(Grade.G1, evaluator.evaluate(defects(90.0, 100.0, null, null, null), 30, custom).finalGrade());
    }
}
