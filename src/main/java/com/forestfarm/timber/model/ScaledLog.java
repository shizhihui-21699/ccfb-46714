package com.forestfarm.timber.model;

import com.forestfarm.timber.scaling.VolumeResult;

import java.math.BigDecimal;
import java.util.List;

/**
 * 一根原木完成检尺、材积、等级评定与计价后的完整结果（码单明细行的数据来源）。
 *
 * @param includedInSheet 是否计入码单汇总（超出国标查定范围且策略为人工/剔除时为 false）
 * @param unitPrice       该树种+最终等级对应的单价（元/m³），无价时为 null
 * @param amount          该行估算金额（元，按结算材积×单价并保留两位），无价时为 null
 */
public record ScaledLog(
        LogReport report,
        String speciesName,
        SpeciesGroup speciesGroup,
        GradedDimensions dimensions,
        VolumeResult volume,
        DefectDecision defect,
        double grossVolumeM3,
        double deductionRate,
        double settleVolumeM3,
        Grade finalGrade,
        BigDecimal unitPrice,
        BigDecimal amount,
        String priceSource,
        List<String> warnings,
        boolean includedInSheet) {

    /** 附带计价信息的副本。 */
    public ScaledLog withPricing(String speciesName, SpeciesGroup group,
                                 BigDecimal unitPrice, BigDecimal amount, String priceSource) {
        return new ScaledLog(report, speciesName, group, dimensions, volume, defect,
                grossVolumeM3, deductionRate, settleVolumeM3, finalGrade,
                unitPrice, amount, priceSource, warnings, includedInSheet);
    }

    /** 标记为不计入汇总（超范围/校验失败由上层另行登记异常）。 */
    public ScaledLog excluded() {
        return new ScaledLog(report, speciesName, speciesGroup, dimensions, volume, defect,
                grossVolumeM3, deductionRate, settleVolumeM3, finalGrade,
                unitPrice, amount, priceSource, warnings, false);
    }
}
