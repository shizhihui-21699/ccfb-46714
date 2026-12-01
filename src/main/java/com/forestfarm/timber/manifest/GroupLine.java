package com.forestfarm.timber.manifest;

import java.math.BigDecimal;
import java.util.List;

/**
 * 码单汇总行：同一车中「同树种 + 同等级」的原木合并计价（用户明确要求分开计价）。
 */
public record GroupLine(
        String speciesCode,
        String speciesName,
        String speciesGroup,
        String gradeLabel,
        int logCount,
        double grossVolumeM3,
        double settleVolumeM3,
        BigDecimal unitPrice,
        BigDecimal amount,
        String priceSource,
        List<String> logIds) {
}
