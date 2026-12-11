package com.wxl.backend.util;

import java.util.List;

import com.wxl.backend.common.BusinessException;
import com.wxl.backend.common.ResultCode;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 个人标签的 JSON 序列化/反序列化。
 */
@Component
public class TagJsonUtil {

    private final ObjectMapper objectMapper;

    public TagJsonUtil(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String toJson(List<String> tags) {
        if (tags == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(tags);
        } catch (Exception ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "标签格式不正确");
        }
    }

    public List<String> fromJson(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception ex) {
            // 历史脏数据不影响查询
            return null;
        }
    }
}
