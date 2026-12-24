package com.concrete.platform.modules.m4.weighbridge;

import com.concrete.platform.common.BizException;
import org.springframework.stereotype.Component;

/**
 * 地磅接口读取适配器占位：待 Q-06 现场联调后按厂商协议实现 HTTP/串口网关读取。
 */
@Component
public class ApiWeighbridgeReader implements WeighbridgeReader {

    @Override
    public String source() {
        return "API";
    }

    @Override
    public Reading read(ReadRequest request) {
        throw BizException.badRequest("地磅读取适配器[API]尚未接入现场设备（Q-06 现场联调待做），请使用手工过磅");
    }
}
