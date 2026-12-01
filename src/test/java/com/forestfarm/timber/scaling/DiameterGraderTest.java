package com.forestfarm.timber.scaling;

import com.forestfarm.timber.model.GradedDimensions;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiameterGraderTest {

    private final DiameterGrader grader = new DiameterGrader();

    private int D(double shortCm, Double longCm) {
        return grader.grade(shortCm, longCm).scalingDiameterCm();
    }

    @Test
    void nearCircularUsesShortDiameter() {
        GradedDimensions r = grader.grade(20.3, 21.1);
        assertEquals(GradedDimensions.Basis.SHORT, r.basis());
        assertEquals(20.3, r.preGradeDiameterCm(), 1e-9);
        assertEquals(20, r.scalingDiameterCm()); // 20.3 按 2cm 进级 → 20
    }

    @Test
    void largeDifferenceUsesAverage() {
        GradedDimensions r = grader.grade(16.0, 20.4);
        assertEquals(GradedDimensions.Basis.AVERAGE, r.basis());
        assertEquals(18.2, r.preGradeDiameterCm(), 1e-9);
        assertEquals(18, r.scalingDiameterCm());
    }

    @Test
    void differenceExactlyTwoCmAverages() {
        // 标准：长短径之差自 2cm 以上取平均
        GradedDimensions r = grader.grade(18.0, 20.0);
        assertEquals(GradedDimensions.Basis.AVERAGE, r.basis());
        assertEquals(19.0, r.preGradeDiameterCm(), 1e-9); // 平均 19
        assertEquals(20, r.scalingDiameterCm()); // 19 按 2cm 进级，余数足 1cm → 20
    }

    @Test
    void differenceJustUnderTwoUsesShort() {
        GradedDimensions r = grader.grade(18.9, 20.8); // 差 1.9
        assertEquals(GradedDimensions.Basis.SHORT, r.basis());
        assertEquals(18, r.scalingDiameterCm()); // 18.9 → 偶数径级 18（余数 0.9<1）
    }

    @Test
    void oneCmGradingHalfUp() {
        assertEquals(14, D(13.5, null));  // 标准明确：直径 13.5cm 可进为 14cm
        assertEquals(13, D(13.4, null));
        assertEquals(13, D(12.5, null));  // 足 0.5 进
        assertEquals(12, D(12.4, null));  // 不足 0.5 舍
        assertEquals(12, D(12.0, null));
    }

    @Test
    void twoCmGradingThresholds() {
        assertEquals(14, D(14.0, null));
        assertEquals(14, D(14.9, null));
        assertEquals(16, D(15.0, null));  // 2cm 单位内尾数足 1cm 增进
        assertEquals(16, D(15.9, null));
        assertEquals(24, D(24.5, null));  // 距 24 档余数 0.5，不足 1
        assertEquals(26, D(25.0, null));
        assertEquals(120, D(120.0, null));
    }

    @Test
    void rawBoundaryHelperMatchesStandardNote() {
        assertEquals(14, DiameterGrader.gradeToLevel(new BigDecimal("13.5")));
        assertEquals(13, DiameterGrader.gradeToLevel(new BigDecimal("13.499"))); // 不足 0.5 舍
        assertEquals(3, DiameterGrader.gradeToLevel(new BigDecimal("3.4")));
    }

    @Test
    void rejectsNonPositive() {
        assertThrows(IllegalArgumentException.class, () -> grader.grade(0, null));
        assertThrows(IllegalArgumentException.class, () -> grader.grade(-5, 10.0));
        assertThrows(IllegalArgumentException.class, () -> grader.grade(10, 0.0));
    }

    @Test
    void swappedMeasurementsAreNormalized() {
        GradedDimensions r = grader.grade(22.0, 18.0); // 上报顺序颠倒
        assertEquals(18.0, r.measuredShortCm(), 1e-9);
        assertEquals(22.0, r.measuredLongCm(), 1e-9);
        assertTrue(r.rawDifferenceCm() >= 3.99);
        assertEquals(GradedDimensions.Basis.AVERAGE, r.basis());
    }
}
