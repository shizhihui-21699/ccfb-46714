package com.forestfarm.timber.manifest;

import com.forestfarm.timber.config.Json;
import com.forestfarm.timber.manifest.ManifestSheet;
import com.forestfarm.timber.model.Grade;
import com.forestfarm.timber.model.LogReport;
import com.forestfarm.timber.model.ScaledLog;
import com.forestfarm.timber.model.TruckManifest;
import com.forestfarm.timber.policy.DefectPolicy;
import com.forestfarm.timber.pricing.PriceBook;
import com.forestfarm.timber.pricing.PriceQuote;
import com.forestfarm.timber.scaling.ScalingEngine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一车原木 → 检尺码单：逐根检尺评定，按「树种 + 最终等级」分组汇总材积与金额，
 * 归集超范围/校验异常，产出可打印、可导出 JSON/CSV 的 {@link ManifestSheet}。
 */
public class ManifestService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ScalingEngine engine;

    public ManifestService() {
        this(new ScalingEngine());
    }

    public ManifestService(ScalingEngine engine) {
        this.engine = engine;
    }

    public ManifestSheet build(TruckManifest manifest, DefectPolicy policy, PriceBook priceBook,
                                ScalingEngine.OutOfRangePolicy outOfRangePolicy) {
        if (manifest == null || manifest.logs() == null || manifest.logs().isEmpty()) {
            throw new IllegalArgumentException("检尺批次为空：至少需要一根原木记录");
        }
        String policyVersion = policy.version == null ? "custom" : policy.version;

        List<ScaledLog> scaledLogs = new ArrayList<>();
        List<ExceptionLine> exceptions = new ArrayList<>();
        List<String> sheetWarnings = new ArrayList<>();

        int seq = 0;
        for (LogReport report : manifest.logs()) {
            seq++;
            String logId = report.logId() == null || report.logId().isBlank()
                    ? ("L" + String.format("%03d", seq)) : report.logId();
            LogReport effective = withId(report, logId);
            try {
                ScaledLog sl = engine.scale(effective, policy, outOfRangePolicy);
                if (!sl.includedInSheet()) {
                    exceptions.add(new ExceptionLine(logId, effective.speciesCode(),
                            "OUT_OF_RANGE", sl.volume().reason()));
                    scaledLogs.add(sl);
                    continue;
                }
                PriceQuote quote = priceBook.quote(effective.speciesCode(), sl.finalGrade());
                ScaledLog priced;
                if (quote == null || quote.unitPrice() == null) {
                    sheetWarnings.add("原木 " + logId + "（" + sl.speciesName() + "·"
                            + sl.finalGrade().label() + "）未查到单价，该组金额待价格科确认");
                    priced = sl.withPricing(sl.speciesName(), sl.speciesGroup(),
                            null, null, "无匹配单价");
                } else {
                    BigDecimal amount = BigDecimal.valueOf(sl.settleVolumeM3())
                            .multiply(quote.unitPrice())
                            .setScale(2, RoundingMode.HALF_UP);
                    priced = sl.withPricing(quote.speciesName(),
                            quote.group() != null ? quote.group() : sl.speciesGroup(),
                            quote.unitPrice(), amount, quote.priceSource());
                }
                scaledLogs.add(priced);
            } catch (RuntimeException e) {
                exceptions.add(new ExceptionLine(logId, effective.speciesCode(),
                        "INPUT_ERROR", e.getMessage()));
            }
        }

        List<GroupLine> groups = buildGroups(scaledLogs);
        groups.sort(groupComparator());

        double totalGross = 0;
        double totalSettle = 0;
        boolean priceComplete = true;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (ScaledLog sl : scaledLogs) {
            if (!sl.includedInSheet()) {
                continue;
            }
            totalGross += sl.grossVolumeM3();
            totalSettle += sl.settleVolumeM3();
        }
        for (GroupLine g : groups) {
            if (g.unitPrice() == null || g.amount() == null) {
                priceComplete = false;
            } else {
                totalAmount = totalAmount.add(g.amount());
            }
        }
        if (!priceComplete) {
            sheetWarnings.add("存在未定价分组，合计金额仅含已定价部分");
        }

        return new ManifestSheet(
                manifest,
                policyVersion,
                outOfRangePolicy.name(),
                scaledLogs,
                groups,
                exceptions,
                manifest.logs().size(),
                (int) scaledLogs.stream().filter(ScaledLog::includedInSheet).count(),
                exceptions.size(),
                round3(totalGross),
                round3(totalSettle),
                totalAmount.setScale(2, RoundingMode.HALF_UP),
                priceComplete,
                sheetWarnings,
                LocalDateTime.now().format(TS));
    }

    private List<GroupLine> buildGroups(List<ScaledLog> logs) {
        Map<String, GroupAcc> accMap = new LinkedHashMap<>();
        for (ScaledLog sl : logs) {
            if (!sl.includedInSheet()) {
                continue;
            }
            String code = sl.report().speciesCode() == null ? "UNKNOWN" : sl.report().speciesCode().trim().toUpperCase();
            String grade = sl.finalGrade().label();
            String key = code + "|" + grade;
            GroupAcc acc = accMap.computeIfAbsent(key,
                    k -> new GroupAcc(code, sl.speciesName(),
                            sl.speciesGroup() == null ? "" : sl.speciesGroup().label(),
                            grade));
            acc.count++;
            acc.gross += sl.grossVolumeM3();
            acc.settle += sl.settleVolumeM3();
            acc.logIds.add(sl.report().logId());
            if (sl.unitPrice() != null) {
                acc.unitPrice = sl.unitPrice();
                acc.priceSource = sl.priceSource();
            }
        }
        List<GroupLine> lines = new ArrayList<>();
        for (GroupAcc acc : accMap.values()) {
            BigDecimal amount = null;
            if (acc.unitPrice != null) {
                amount = BigDecimal.valueOf(acc.settle)
                        .multiply(acc.unitPrice)
                        .setScale(2, RoundingMode.HALF_UP);
            }
            lines.add(new GroupLine(acc.code, acc.name, acc.groupLabel, acc.grade,
                    acc.count, round3(acc.gross), round3(acc.settle),
                    acc.unitPrice, amount, acc.priceSource, List.copyOf(acc.logIds)));
        }
        return lines;
    }

    /** 汇总排序：按价格本/目录中的树种出现顺序，再按等级由高到低。 */
    private Comparator<GroupLine> groupComparator() {
        return Comparator
                .comparingInt((GroupLine g) -> speciesOrder(g.speciesCode()))
                .thenComparing(g -> Grade.fromLabel(g.gradeLabel()).rank());
    }

    private int speciesOrder(String code) {
        if (code == null) {
            return 999;
        }
        return switch (code.trim().toUpperCase()) {
            case "SHANMU" -> 1;
            case "MAWEISONG" -> 2;
            case "LUOYESONG" -> 3;
            case "HONGSONG" -> 4;
            case "ZHANGZISONG" -> 5;
            case "YUNSHAN" -> 6;
            case "LENGSHAN" -> 7;
            case "LIMU" -> 21;
            case "HUAMU" -> 22;
            case "YANGMU" -> 23;
            case "FENGXIANG" -> 24;
            case "DUANMU" -> 25;
            case "SHUIQULIU" -> 26;
            case "ZAMU" -> 31;
            default -> 100;
        };
    }

    private LogReport withId(LogReport r, String id) {
        if (id.equals(r.logId())) {
            return r;
        }
        return new LogReport(id, r.speciesCode(), r.shortDiameterCm(), r.longDiameterCm(),
                r.lengthM(), r.defects(), r.note());
    }

    private static double round3(double v) {
        return BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    /** 仅供需要直接拿 JSON 字符串的调用方使用。 */
    public String toJson(ManifestSheet sheet) {
        return Json.toPretty(sheet);
    }

    private static final class GroupAcc {
        final String code;
        final String name;
        final String groupLabel;
        final String grade;
        int count;
        double gross;
        double settle;
        BigDecimal unitPrice;
        String priceSource;
        final List<String> logIds = new ArrayList<>();

        GroupAcc(String code, String name, String groupLabel, String grade) {
            this.code = code;
            this.name = name;
            this.groupLabel = groupLabel;
            this.grade = grade;
        }
    }
}
