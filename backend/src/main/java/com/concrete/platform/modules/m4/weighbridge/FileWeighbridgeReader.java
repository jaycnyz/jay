package com.concrete.platform.modules.m4.weighbridge;

import com.concrete.platform.common.BizException;
import org.springframework.stereotype.Component;

/**
 * 地磅文件读取适配器占位：待 Q-06 现场联调后解析地磅导出的文本/CSV 文件。
 */
@Component
public class FileWeighbridgeReader implements WeighbridgeReader {

    @Override
    public String source() {
        return "FILE";
    }

    @Override
    public Reading read(ReadRequest request) {
        throw BizException.badRequest("地磅读取适配器[FILE]尚未接入现场设备（Q-06 现场联调待做），请使用手工过磅");
    }
}
