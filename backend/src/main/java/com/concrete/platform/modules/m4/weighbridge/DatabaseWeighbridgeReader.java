package com.concrete.platform.modules.m4.weighbridge;

import com.concrete.platform.common.BizException;
import org.springframework.stereotype.Component;

/**
 * 地磅数据库读取适配器占位：待 Q-06 现场联调后接入地磅厂商数据库/中间表。
 */
@Component
public class DatabaseWeighbridgeReader implements WeighbridgeReader {

    @Override
    public String source() {
        return "DATABASE";
    }

    @Override
    public Reading read(ReadRequest request) {
        throw BizException.badRequest("地磅读取适配器[DATABASE]尚未接入现场设备（Q-06 现场联调待做），请使用手工过磅");
    }
}
