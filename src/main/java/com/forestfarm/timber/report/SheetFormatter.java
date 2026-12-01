package com.forestfarm.timber.report;

import com.forestfarm.timber.manifest.ExceptionLine;
import com.forestfarm.timber.manifest.GroupLine;
import com.forestfarm.timber.manifest.ManifestSheet;
import com.forestfarm.timber.model.ScaledLog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 检尺码单的文本/CSV 渲染。文本版按中文显示宽度对齐，可直接打印或粘贴；
 * CSV 版供 Excel/对账系统导入（UTF-8，带表头）。
 */
public final class SheetFormatter {

    /** 文本码单的版面宽度（按显示列计，明细列宽合计约 163 列）。 */
    private static final int W = 164;

    private SheetFormatter() {
    }

    public static String formatText(ManifestSheet s) {
        StringBuilder sb = new StringBuilder();
        String rule = "─".repeat(W);

        sb.append("=".repeat(W)).append('\n');
        sb.append(center("国有林场 · 原木检尺码单", W)).append('\n');
        sb.append("=".repeat(W)).append('\n');
        var m = s.manifest();
        sb.append("车号：").append(nvl(m.truckNo(), "—"))
                .append("    楞场：").append(nvl(m.yard(), "—"))
                .append("    检尺员：").append(nvl(m.scaler(), "—"))
                .append("    检尺日期：").append(nvl(m.date(), "—"))
                .append("    出单时间：").append(s.generatedAt()).append('\n');
        if (m.remark() != null && !m.remark().isBlank()) {
            sb.append("备注：").append(m.remark()).append('\n');
        }
        sb.append("策略口径：").append(s.policyVersion())
                .append("；表外组合处置：").append(s.outOfRangePolicy()).append('\n');
        sb.append(rule).append('\n');

        // ---------- 逐根明细 ----------
        String[] head = {"序号", "检尺单号", "树种", "短径cm", "长径cm", "检尺径cm",
                "材长m", "检尺长m", "材积m³", "等级", "扣尺%", "结算材积", "单价元/m³", "金额元", "状态/说明"};
        int[] widths = {4, 11, 11, 7, 7, 9, 7, 8, 10, 6, 7, 10, 12, 10, 30};
        sb.append(row(head, widths)).append('\n');
        sb.append("-".repeat(W)).append('\n');

        int idx = 0;
        for (ScaledLog sl : s.logs()) {
            idx++;
            var d = sl.dimensions();
            var v = sl.volume();
            String vol = v.scalable() ? fmt(v.volumeM3(), v.decimals()) : "—";
            String settle = sl.includedInSheet() ? fmt(sl.settleVolumeM3(), 3) : "—";
            String price = sl.unitPrice() == null ? "—" : sl.unitPrice().stripTrailingZeros().toPlainString();
            String amount = sl.amount() == null ? "—" : sl.amount().toPlainString();
            String gradeText = sl.includedInSheet() ? sl.finalGrade().label() : "待判";
            String status;
            if (!sl.includedInSheet()) {
                status = "待人工：" + (v.reason() == null ? "超出查定范围" : v.reason());
            } else {
                List<String> parts = new ArrayList<>();
                if (sl.defect() != null && !"无上报缺陷".equals(sl.defect().drivingDefect())) {
                    parts.add(sl.defect().drivingDefect() + "→" + sl.finalGrade().label());
                }
                if (sl.warnings() != null) {
                    parts.addAll(sl.warnings());
                }
                status = String.join("；", parts);
            }
            String[] cells = {
                    String.valueOf(idx),
                    nvl(sl.report().logId(), ""),
                    sl.speciesName(),
                    fmt(d.measuredShortCm(), 1),
                    Double.isNaN(d.measuredLongCm()) ? "—" : fmt(d.measuredLongCm(), 1),
                    String.valueOf(d.scalingDiameterCm()),
                    fmt(d.measuredLengthM(), 2),
                    fmt(d.scalingLengthM(), 1),
                    vol,
                    gradeText,
                    fmt(sl.deductionRate() * 100, 1),
                    settle,
                    price,
                    amount,
                    truncateVisual(status, 30)
            };
            sb.append(row(cells, widths)).append('\n');
        }
        sb.append(rule).append('\n');

        // ---------- 树种+等级汇总计价 ----------
        sb.append(center("汇总计价（同一车按树种、等级分开；金额 = 结算材积 × 等级单价）", W)).append('\n');
        String[] ghead = {"树种代码", "树种", "大类", "等级", "根数", "检尺材积m³", "结算材积m³", "单价元/m³", "金额元", "单价来源"};
        int[] gw = {12, 12, 8, 6, 6, 13, 13, 12, 12, 34};
        sb.append(row(ghead, gw)).append('\n');
        sb.append("-".repeat(W)).append('\n');
        for (GroupLine g : s.groups()) {
            String[] cells = {
                    nvl(g.speciesCode(), ""),
                    g.speciesName(),
                    nvl(g.speciesGroup(), ""),
                    g.gradeLabel(),
                    String.valueOf(g.logCount()),
                    fmt(g.grossVolumeM3(), 3),
                    fmt(g.settleVolumeM3(), 3),
                    g.unitPrice() == null ? "待定价" : g.unitPrice().toPlainString(),
                    g.amount() == null ? "—" : g.amount().toPlainString(),
                    nvl(g.priceSource(), "")
            };
            sb.append(row(cells, gw)).append('\n');
        }
        sb.append("-".repeat(W)).append('\n');
        sb.append("合计：上报 ").append(s.totalReportedLogs()).append(" 根，计入码单 ")
                .append(s.includedLogs()).append(" 根，异常/待处理 ").append(s.exceptionLogs())
                .append(" 根；检尺材积合计 ").append(fmt(s.totalGrossVolumeM3(), 3))
                .append(" m³，结算材积合计 ").append(fmt(s.totalSettleVolumeM3(), 3))
                .append(" m³；金额合计 ¥").append(s.totalAmount().toPlainString())
                .append(s.priceComplete() ? "" : "（含未定价分组，仅供参考）").append('\n');

        if (!s.exceptions().isEmpty()) {
            sb.append(rule).append('\n');
            sb.append(center("异常 / 待人工处理清单（不进入自动汇总）", W)).append('\n');
            for (ExceptionLine e : s.exceptions()) {
                sb.append("• [").append(e.category()).append("] 单号 ")
                        .append(nvl(e.logId(), "—")).append(" 树种 ")
                        .append(nvl(e.speciesCode(), "—")).append("：").append(e.reason()).append('\n');
            }
        }
        if (!s.sheetWarnings().isEmpty()) {
            sb.append(rule).append('\n');
            for (String w : s.sheetWarnings()) {
                sb.append("⚠ ").append(w).append('\n');
            }
        }
        sb.append(rule).append('\n');
        sb.append("依据：GB/T 4814-2013《原木材积表》四段公式；GB/T 144《原木检验》检尺径/检尺长进级与缺陷检量；")
                .append("GB/T 143-2006《锯切用原木》缺陷允许限度。\n");
        sb.append("本单由木材检尺服务自动生成，正式结算以检尺员、检验员复核签字及合同约定为准。\n");
        return sb.toString();
    }

    /** 逐根明细 CSV（UTF-8），含检尺过程量与计价结果。 */
    public static String toCsv(ManifestSheet s) {
        StringBuilder sb = new StringBuilder();
        sb.append("检尺单号,车号,楞场,检尺员,日期,树种代码,树种,短径cm,长径cm,长短径差cm,")
                .append("径级依据,进舍前直径cm,检尺径cm,材长m,厘米截位长m,检尺长m,舍掉尾数m,")
                .append("材积分段,单根材积m3,修约位数,等级,评定依据,扣尺比例,结算材积m3,单价元每m3,金额元,")
                .append("是否计入汇总,告警/说明\n");
        var m = s.manifest();
        for (ScaledLog sl : s.logs()) {
            var d = sl.dimensions();
            var v = sl.volume();
            String[] fields = {
                    nvl(sl.report().logId(), ""),
                    nvl(m.truckNo(), ""), nvl(m.yard(), ""), nvl(m.scaler(), ""), nvl(m.date(), ""),
                    nvl(sl.report().speciesCode(), ""), sl.speciesName(),
                    fmt(d.measuredShortCm(), 2),
                    Double.isNaN(d.measuredLongCm()) ? "" : fmt(d.measuredLongCm(), 2),
                    fmt(d.rawDifferenceCm(), 2),
                    d.basis() == null ? "" : d.basis().name(),
                    fmt(d.preGradeDiameterCm(), 2),
                    String.valueOf(d.scalingDiameterCm()),
                    fmt(d.measuredLengthM(), 3),
                    fmt(d.lengthCmTruncatedM(), 2),
                    fmt(d.scalingLengthM(), 2),
                    fmt(d.lengthTailDiscardedM(), 2),
                    v.branch() == null ? "" : v.branch().name(),
                    v.scalable() ? fmt(v.volumeM3(), v.decimals()) : "",
                    String.valueOf(v.decimals()),
                    sl.finalGrade().label(),
                    sl.defect().drivingDefect(),
                    fmt(sl.deductionRate(), 4),
                    sl.includedInSheet() ? fmt(sl.settleVolumeM3(), 4) : "",
                    sl.unitPrice() == null ? "" : sl.unitPrice().toPlainString(),
                    sl.amount() == null ? "" : sl.amount().toPlainString(),
                    sl.includedInSheet() ? "是" : "否",
                    csvJoin(sl.warnings())
            };
            sb.append(csvLine(fields)).append('\n');
        }
        return sb.toString();
    }

    // ----------------- 文本对齐辅助 -----------------

    private static String row(String[] cells, int[] widths) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            String cell = cells[i] == null ? "" : cells[i];
            sb.append(padVisual(cell, widths[i]));
            if (i < cells.length - 1) {
                sb.append(' ');
            }
        }
        return sb.toString().stripTrailing();
    }

    /** 按显示宽度（中日韩全角字符计 2）右侧补空格。 */
    static String padVisual(String s, int width) {
        int w = visualWidth(s);
        if (w >= width) {
            return s;
        }
        return s + " ".repeat(width - w);
    }

    static int visualWidth(String s) {
        int w = 0;
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            w += isWide(cp) ? 2 : 1;
            i += Character.charCount(cp);
        }
        return w;
    }

    private static boolean isWide(int cp) {
        return (cp >= 0x1100 && cp <= 0x115F)
                || (cp >= 0x2E80 && cp <= 0xA4CF && cp != 0x303F)
                || (cp >= 0xAC00 && cp <= 0xD7A3)
                || (cp >= 0xF900 && cp <= 0xFAFF)
                || (cp >= 0xFE30 && cp <= 0xFE4F)
                || (cp >= 0xFF00 && cp <= 0xFF60)
                || (cp >= 0xFFE0 && cp <= 0xFFE6)
                || cp >= 0x20000;
    }

    private static String center(String text, int totalWidth) {
        int w = visualWidth(text);
        int left = Math.max(0, (totalWidth - w) / 2);
        return " ".repeat(left) + text;
    }

    private static String truncateVisual(String s, int maxWidth) {
        if (visualWidth(s) <= maxWidth) {
            return s;
        }
        StringBuilder out = new StringBuilder();
        int w = 0;
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            int cw = isWide(cp) ? 2 : 1;
            if (w + cw + 1 > maxWidth) {
                out.append('…');
                break;
            }
            out.appendCodePoint(cp);
            w += cw;
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    private static String csvLine(String[] fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            String f = fields[i] == null ? "" : fields[i];
            if (f.contains(",") || f.contains("\"") || f.contains("\n")) {
                sb.append('"').append(f.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(f);
            }
        }
        return sb.toString();
    }

    private static String csvJoin(List<String> list) {
        return list == null ? "" : String.join("；", list);
    }

    private static String fmt(double v, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", v);
    }

    private static String nvl(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }
}
