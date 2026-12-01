package com.forestfarm.timber.manifest;

import com.forestfarm.timber.config.ConfigLoader;
import com.forestfarm.timber.config.Json;
import com.forestfarm.timber.model.ScaledLog;
import com.forestfarm.timber.model.TruckManifest;
import com.forestfarm.timber.policy.DefectPolicy;
import com.forestfarm.timber.report.SheetFormatter;
import com.forestfarm.timber.scaling.ScalingEngine;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManifestServiceTest {

    private static TruckManifest truck;
    private static ConfigLoader.AppConfig config;

    @BeforeAll
    static void loadSample() throws Exception {
        truck = Json.read(Path.of("samples/truck-001.json"), TruckManifest.class);
        config = ConfigLoader.load(null);
    }

    private ManifestSheet build(DefectPolicy policy) {
        return new ManifestService().build(truck, policy, config.priceBook(),
                ScalingEngine.OutOfRangePolicy.MANUAL_REVIEW);
    }

    private Map<String, ScaledLog> byId(ManifestSheet sheet) {
        return sheet.logs().stream().collect(Collectors.toMap(
                l -> l.report().logId(), Function.identity(), (a, b) -> a));
    }

    @Test
    void buildsSheetWithGroupsTotalsAndException() {
        ManifestSheet sheet = build(config.policy());

        assertEquals(13, sheet.totalReportedLogs());
        assertEquals(12, sheet.includedLogs());
        assertEquals(1, sheet.exceptionLogs());
        assertEquals("L013", sheet.exceptions().get(0).logId());
        assertEquals("OUT_OF_RANGE", sheet.exceptions().get(0).category());
        assertTrue(sheet.exceptions().get(0).reason().contains("4~120"));

        Map<String, ScaledLog> byId = byId(sheet);

        // 关键检尺链路
        ScaledLog l007 = byId.get("L007");
        assertEquals(12, l007.dimensions().scalingDiameterCm());
        assertEquals("SMALL", l007.volume().branch().name());
        assertEquals(0.027, l007.volume().volumeM3(), 1e-9);
        assertEquals("一等", l007.finalGrade().label());

        ScaledLog l008 = byId.get("L008");
        assertEquals(14, l008.dimensions().scalingDiameterCm()); // 13.5 → 14
        assertEquals(0.045, l008.volume().volumeM3(), 1e-9);

        assertEquals("二等", byId.get("L003").finalGrade().label());   // 弯曲 3.0%
        assertEquals("三等", byId.get("L005").finalGrade().label());   // 弯曲 6.0%
        assertEquals("等外", byId.get("L006").finalGrade().label());   // 心腐 62.5%
        assertEquals("三等", byId.get("L010").finalGrade().label());  // 心边腐并发降等
        assertEquals(30, byId.get("L010").dimensions().scalingDiameterCm());

        ScaledLog l011 = byId.get("L011");
        assertEquals(1.6, l011.dimensions().scalingLengthM(), 1e-9);
        assertEquals("SHORT", l011.volume().branch().name());
        assertEquals(0.010, l011.volume().volumeM3(), 1e-9);

        ScaledLog l012 = byId.get("L012");
        assertEquals("LONG", l012.volume().branch().name());
        assertEquals(3.360, l012.volume().volumeM3(), 1e-9);

        // L013 超范围不计入汇总
        assertFalse(byId.get("L013").includedInSheet());
    }

    @Test
    void groupsBySpeciesAndGradeWithMoney() {
        ManifestSheet sheet = build(config.policy());
        Map<String, GroupLine> groupKey = sheet.groups().stream()
                .collect(Collectors.toMap(g -> g.speciesCode() + "|" + g.gradeLabel(), g -> g));

        assertEquals(10, sheet.groups().size());

        GroupLine shanmuG1 = groupKey.get("SHANMU|一等");
        assertNotNull(shanmuG1);
        assertEquals(2, shanmuG1.logCount());
        assertEquals(0.177, shanmuG1.settleVolumeM3(), 1e-6);
        assertEquals(new BigDecimal("1250"), shanmuG1.unitPrice());
        assertEquals(new BigDecimal("221.25"), shanmuG1.amount());

        GroupLine limuG3 = groupKey.get("LIMU|三等");
        assertEquals(2, limuG3.logCount()); // L005 弯曲三等 + L010 并发三等
        assertEquals(new BigDecimal("831.04"), limuG3.amount());

        GroupLine yangmuOut = groupKey.get("YANGMU|等外");
        assertEquals(1, yangmuOut.logCount());
        assertEquals(new BigDecimal("41.10"), yangmuOut.amount());

        assertEquals(new BigDecimal("7535.07"), sheet.totalAmount());
        assertEquals(6.534, sheet.totalSettleVolumeM3(), 1e-6);
        assertTrue(sheet.priceComplete());
    }

    @Test
    void deductionPolicyReducesSettleVolume() {
        ManifestSheet sheet = build(DefectPolicy.deduction());
        Map<String, ScaledLog> byId = byId(sheet);

        ScaledLog l004 = byId.get("L004");
        assertEquals(0.16, l004.deductionRate(), 1e-9); // (8.8/22)^2
        assertTrue(l004.settleVolumeM3() < l004.grossVolumeM3());

        ScaledLog l010 = byId.get("L010");
        assertEquals(0.16, l010.deductionRate(), 1e-9); // (12/30)^2

        double settleSum = sheet.logs().stream().filter(ScaledLog::includedInSheet)
                .mapToDouble(ScaledLog::settleVolumeM3).sum();
        assertTrue(settleSum < sheet.totalGrossVolumeM3() + 1e-9);
    }

    @Test
    void textSheetAndCsvRender() {
        ManifestSheet sheet = build(config.policy());
        String text = SheetFormatter.formatText(sheet);
        assertTrue(text.contains("原木检尺码单"));
        assertTrue(text.contains("CL-20261202-07"));
        assertTrue(text.contains("汇总计价"));
        assertTrue(text.contains("7535.07"));
        assertTrue(text.contains("L013"));
        assertTrue(text.contains("异常 / 待人工处理清单"));

        String csv = SheetFormatter.toCsv(sheet);
        assertTrue(csv.startsWith("检尺单号,车号"));
        assertTrue(csv.contains("L010"));
        // CSV 中 L013 行的「是否计入汇总」为 否
        long l013Lines = csv.lines().filter(l -> l.startsWith("L013,")).count();
        assertEquals(1, l013Lines);
        assertTrue(csv.lines().filter(l -> l.startsWith("L013,")).findFirst().get().contains(",否,"));
    }

    @Test
    void unknownSpeciesStillSheetedWithDefaultPrice() throws Exception {
        String json = """
                {
                  "truckNo": "T-UNKNOWN", "yard": "X", "scaler": "测试", "date": "2026-12-02",
                  "logs": [
                    {"logId":"U1","speciesCode":"MYSTERY_TREE","shortDiameterCm":20,"lengthM":4.0}
                  ]
                }
                """;
        TruckManifest m = Json.mapper().readValue(json, TruckManifest.class);
        ManifestSheet sheet = new ManifestService().build(m, DefectPolicy.standard(),
                config.priceBook(), ScalingEngine.OutOfRangePolicy.MANUAL_REVIEW);
        assertEquals(1, sheet.groups().size());
        // 未收录树种走全场默认一等价 800
        assertEquals(new BigDecimal("800"), sheet.groups().get(0).unitPrice());
    }
}
