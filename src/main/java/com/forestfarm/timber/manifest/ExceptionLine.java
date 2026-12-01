package com.forestfarm.timber.manifest;

/**
 * 码单异常/待人工处理行：录入校验失败或分级结果超出 GB/T 4814-2013 查定范围的原木。
 * 这些原木不进入自动汇总，需检尺技术员按行业做法处理（见 README「表外处理策略」）。
 */
public record ExceptionLine(
        String logId,
        String speciesCode,
        String category,
        String reason) {
}
