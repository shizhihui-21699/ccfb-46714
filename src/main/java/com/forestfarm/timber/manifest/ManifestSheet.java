package com.forestfarm.timber.manifest;

import com.forestfarm.timber.model.ScaledLog;
import com.forestfarm.timber.model.TruckManifest;

import java.math.BigDecimal;
import java.util.List;

/**
 * 一张检尺码单：表头信息 + 逐根明细 + 树种/等级汇总 + 异常清单 + 合计。
 */
public record ManifestSheet(
        TruckManifest manifest,
        String policyVersion,
        String outOfRangePolicy,
        List<ScaledLog> logs,
        List<GroupLine> groups,
        List<ExceptionLine> exceptions,
        int totalReportedLogs,
        int includedLogs,
        int exceptionLogs,
        double totalGrossVolumeM3,
        double totalSettleVolumeM3,
        BigDecimal totalAmount,
        boolean priceComplete,
        List<String> sheetWarnings,
        String generatedAt) {
}
