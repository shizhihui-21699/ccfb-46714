package com.forestfarm.timber.model;

/**
 * 一项扣尺（材积扣减）记录。
 *
 * @param reason 扣尺事由
 * @param basis  计算依据
 * @param rate   扣减比例（0~1），结算材积 = 检尺材积 × (1 - rate)
 */
public record Deduction(
        String reason,
        String basis,
        double rate) {
}
