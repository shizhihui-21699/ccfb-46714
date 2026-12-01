package com.forestfarm.timber.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * 一车（一个检尺批次）原木的上报单。一辆车对应一张检尺码单。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TruckManifest(
        String truckNo,
        String yard,
        String scaler,
        String date,
        List<LogReport> logs,
        String remark) {
}
