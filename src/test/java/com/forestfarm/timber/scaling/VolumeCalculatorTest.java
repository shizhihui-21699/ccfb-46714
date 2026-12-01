package com.forestfarm.timber.scaling;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 材积公式测试：data/gbt4814-verified-cells.csv 中的期望值来自
 * GB/T 4814-2013 标准扫描表格值与公开速查表（人工转录核对），
 * 覆盖四段公式与修约位数。
 */
class VolumeCalculatorTest {

    private final VolumeCalculator calc = new VolumeCalculator();

    record Cell(int d, double l, double expected, String branch) {
    }

    @Test
    void matchesOfficialTableVerifiedCells() throws Exception {
        Path csv = Path.of("data/gbt4814-verified-cells.csv");
        assertTrue(Files.isRegularFile(csv), "核对数据文件应存在: " + csv.toAbsolutePath());
        List<Cell> cells = new ArrayList<>();
        for (String line : Files.readAllLines(csv)) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith("d_cm")) {
                continue;
            }
            String[] f = line.split(",");
            cells.add(new Cell(Integer.parseInt(f[0].trim()),
                    Double.parseDouble(f[1].trim()),
                    Double.parseDouble(f[2].trim()),
                    f[3].trim()));
        }
        assertFalse(cells.isEmpty());
        int checked = 0;
        for (Cell c : cells) {
            VolumeResult r = calc.calculate(c.d(), c.l());
            assertTrue(r.scalable(), () -> "组合 D=" + c.d() + " L=" + c.l() + " 应可算: " + r.reason());
            assertEquals(VolumeBranch.valueOf(c.branch()), r.branch(),
                    () -> "分段不符 D=" + c.d() + " L=" + c.l());
            assertEquals(c.expected(), r.volumeM3(), 1e-6,
                    () -> "材积不符 D=" + c.d() + " L=" + c.l()
                            + " expected=" + c.expected() + " actual=" + r.volumeM3()
                            + " raw=" + r.rawVolumeM3());
            checked++;
        }
        assertTrue(checked >= 45, "应核对至少 45 个官方格值，实际 " + checked);
    }

    @Test
    void roundingDecimalsByDiameter() {
        // D=4~7 保留四位；D>=8 保留三位
        assertEquals(4, VolumeBranch.decimalsFor(4));
        assertEquals(4, VolumeBranch.decimalsFor(7));
        assertEquals(3, VolumeBranch.decimalsFor(8));
        assertEquals(3, VolumeBranch.decimalsFor(120));

        VolumeResult d4 = calc.calculate(4, 2.0);
        assertEquals(0.0041, d4.volumeM3(), 1e-9); // 0.00408565 → 0.0041（四位）
        assertEquals(4, d4.decimals());

        VolumeResult d6 = calc.calculate(6, 2.0);
        assertEquals(0.0079, d6.volumeM3(), 1e-9);
    }

    @Test
    void segmentRoutingBoundaries() {
        assertEquals(VolumeBranch.SMALL, VolumeCalculator.route(13, 5.0));
        assertEquals(VolumeBranch.SMALL, VolumeCalculator.route(4, 2.0));
        assertEquals(VolumeBranch.LARGE, VolumeCalculator.route(14, 2.0));
        assertEquals(VolumeBranch.LARGE, VolumeCalculator.route(120, 10.0));
        assertEquals(VolumeBranch.SHORT, VolumeCalculator.route(8, 1.5));
        assertEquals(VolumeBranch.SHORT, VolumeCalculator.route(120, 0.5));
        assertEquals(VolumeBranch.LONG, VolumeCalculator.route(14, 10.2));
        assertEquals(VolumeBranch.LONG, VolumeCalculator.route(120, 20.0));

        // 空档与约束外组合不可算
        assertNull(VolumeCalculator.route(6, 1.5));    // 短原木段要求 D>=8
        assertEquals(VolumeBranch.SHORT, VolumeCalculator.route(13, 1.5)); // D13 满足短原木
        assertNull(VolumeCalculator.route(20, 1.95));  // 1.9~2.0 之间不在任何分段（网格上不会出现）
        assertNull(VolumeCalculator.route(20, 10.1));  // 10.0~10.2 空档
        assertNull(VolumeCalculator.route(121, 4.0));  // 超径级上限
    }

    @Test
    void outOfRangeCombinationsReported() {
        VolumeResult tooSmallD = calc.calculate(3, 2.2);
        assertFalse(tooSmallD.scalable());
        assertTrue(tooSmallD.reason().contains("4~120"));

        VolumeResult tooLong = calc.calculate(20, 21.0);
        assertFalse(tooLong.scalable());

        VolumeResult gap = calc.calculate(20, 10.1);
        assertFalse(gap.scalable());
        assertTrue(gap.reason().contains("空档"));

        VolumeResult shortSmallD = calc.calculate(6, 1.0);
        assertFalse(shortSmallD.scalable());
        assertTrue(shortSmallD.reason().contains("D≥8"));
    }

    @Test
    void forcedCalculationReturnsReferenceWithWarning() {
        VolumeResult forced = calc.calculateForced(3, 2.2);
        assertTrue(forced.scalable());
        assertTrue(forced.source().contains("外推参考"));
        assertEquals(VolumeBranch.SMALL, forced.branch());
    }

    @Test
    void classicTableSpotValues() {
        assertEquals(0.019, calc.calculate(10, 2.0).volumeM3(), 1e-9);
        assertEquals(0.027, calc.calculate(12, 2.0).volumeM3(), 1e-9);
        assertEquals(0.036, calc.calculate(14, 2.0).volumeM3(), 1e-9);
        assertEquals(0.160, calc.calculate(20, 4.0).volumeM3(), 1e-9);
        assertEquals(0.549, calc.calculate(30, 6.0).volumeM3(), 1e-9);
        assertEquals(0.131, calc.calculate(40, 1.0).volumeM3(), 1e-9);
        assertEquals(1.244, calc.calculate(30, 12.0).volumeM3(), 1e-9);
    }
}
