package com.lzh.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;

/** 只接受真正的 JSON 布尔值，避免字符串或数字被静默转换。 */
public record NotificationSettingsDTO(boolean reviewPublishEnabled) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static NotificationSettingsDTO parse(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1
                || !body.path("reviewPublishEnabled").isBoolean()) {
            throw new IllegalArgumentException("reviewPublishEnabled 必须为布尔值");
        }
        return new NotificationSettingsDTO(body.get("reviewPublishEnabled").booleanValue());
    }
}
