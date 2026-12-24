package com.concrete.platform.modules.m4.weighbridge;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * 地磅读取适配扩展点：预留 DATABASE（数据库）/ API（接口）/ FILE（文件）三种方式，
 * Q-06 现场联调待做；当前无设备时使用 MANUAL 手工过磅。
 */
public interface WeighbridgeReader {

    String source();

    Reading read(ReadRequest request);

    record ReadRequest(String deviceCode, String vehicleNo, Map<String, String> params) {
    }

    record Reading(BigDecimal grossWeight, BigDecimal tareWeight, BigDecimal netWeight,
                   String vehicleNo, Instant weighedAt, String rawPayload) {
    }
}
