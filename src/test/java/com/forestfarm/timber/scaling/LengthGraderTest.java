package com.forestfarm.timber.scaling;

import com.forestfarm.timber.model.GradedDimensions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LengthGraderTest {

    private final LengthGrader grader = new LengthGrader();

    private GradedDimensions diameterStub() {
        return new GradedDimensions(20, 20, 0, GradedDimensions.Basis.SHORT, 20, 20,
                0, 0, 0, 0);
    }

    @Test
    void truncatesTailToZeroPointTwoGrade() {
        GradedDimensions r = grader.grade(4.17, diameterStub());
        assertEquals(4.17, r.measuredLengthM(), 1e-9);
        assertEquals(4.17, r.lengthCmTruncatedM(), 1e-9); // 量至厘米
        assertEquals(4.0, r.scalingLengthM(), 1e-9);       // 进级后尾数舍掉
        assertEquals(0.17, r.lengthTailDiscardedM(), 1e-9);
    }

    @Test
    void exactGradeStays() {
        assertEquals(4.2, grader.grade(4.2, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(2.0, grader.grade(2.0, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(12.4, grader.grade(12.4, diameterStub()).scalingLengthM(), 1e-9);
    }

    @Test
    void floorBehaviorAcrossGrid() {
        assertEquals(3.8, grader.grade(3.99, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(3.8, grader.grade(3.98, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(1.4, grader.grade(1.5, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(1.6, grader.grade(1.6, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(0.8, grader.grade(0.95, diameterStub()).scalingLengthM(), 1e-9);
    }

    @Test
    void cmSubCentimeterIsDiscardedFirst() {
        // 4.179m → 量至厘米 4.17 → 长级 4.0
        GradedDimensions r = grader.grade(4.179, diameterStub());
        assertEquals(4.17, r.lengthCmTruncatedM(), 1e-9);
        assertEquals(4.0, r.scalingLengthM(), 1e-9);
    }

    @Test
    void configurableStepHalfMeter() {
        LengthGrader half = new LengthGrader(0.5);
        assertEquals(1.5, half.grade(1.5, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(4.0, half.grade(4.17, diameterStub()).scalingLengthM(), 1e-9);
        assertEquals(0.5, half.grade(0.9, diameterStub()).scalingLengthM(), 1e-9);
    }

    @Test
    void rejectsBadLength() {
        assertThrows(IllegalArgumentException.class, () -> grader.grade(0, diameterStub()));
        assertThrows(IllegalArgumentException.class, () -> grader.grade(-1, diameterStub()));
        assertThrows(IllegalArgumentException.class, () -> new LengthGrader(0));
    }
}
