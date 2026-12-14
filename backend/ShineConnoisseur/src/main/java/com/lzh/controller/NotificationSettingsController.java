package com.lzh.controller;

import com.lzh.common.Result;
import com.lzh.dto.NotificationSettingsDTO;
import com.lzh.mapper.NotificationSettingsMapper;
import com.lzh.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequiredArgsConstructor
@RequestMapping("/users/me/notification-settings")
@Tag(name="通知设置")
public class NotificationSettingsController {
    private final NotificationSettingsMapper mapper;

    @GetMapping
    public Result get() {
        return Result.ok(new NotificationSettingsDTO(!Boolean.FALSE.equals(mapper.enabled(UserHolder.getUser().getId()))));
    }

    @PutMapping
    public Result save(@RequestBody NotificationSettingsDTO dto) {
        mapper.save(UserHolder.getUser().getId(),dto.reviewPublishEnabled());
        return Result.ok(dto);
    }
}
