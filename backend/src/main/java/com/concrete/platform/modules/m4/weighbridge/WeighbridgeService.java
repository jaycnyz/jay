package com.concrete.platform.modules.m4.weighbridge;

import com.concrete.platform.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WeighbridgeService {

    private final Map<String, WeighbridgeReader> readers = new LinkedHashMap<>();

    public WeighbridgeService(List<WeighbridgeReader> readers) {
        readers.forEach(reader -> this.readers.put(reader.source(), reader));
    }

    public List<AdapterInfo> adapters() {
        List<AdapterInfo> result = new ArrayList<>();
        result.add(new AdapterInfo("MANUAL", true, "手工录入毛重/皮重/净重（当前默认方式）"));
        for (String source : List.of("DATABASE", "API", "FILE")) {
            result.add(new AdapterInfo(source, false, "预留地磅读取扩展点，待 Q-06 现场联调接入"));
        }
        return result;
    }

    public WeighbridgeReader.Reading read(String source, WeighbridgeReader.ReadRequest request) {
        String normalized = StringUtils.hasText(source) ? source.trim().toUpperCase() : "MANUAL";
        if ("MANUAL".equals(normalized)) {
            throw BizException.badRequest("手工模式请调用手工过磅接口 POST /api/m4/weighbills 录入毛重/皮重/净重");
        }
        WeighbridgeReader reader = readers.get(normalized);
        if (reader == null) {
            throw BizException.badRequest("不支持的地磅读取方式：" + source);
        }
        return reader.read(request);
    }

    public record AdapterInfo(String source, boolean supported, String note) {
    }
}
