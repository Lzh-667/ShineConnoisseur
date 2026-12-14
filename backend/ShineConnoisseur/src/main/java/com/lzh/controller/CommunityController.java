package com.lzh.controller;

import com.lzh.common.Result;
import com.lzh.service.IReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/community")
@Tag(name = "社区模块", description = "当前用户关注作者的影评动态")
public class CommunityController {
    @Resource
    private IReviewService reviewService;

    @GetMapping("/following")
    @Operation(summary = "关注动态", description = "按首次发布时间倒序，使用返回的游标继续加载")
    public Result following(@RequestParam(required = false) String cursor) {
        return reviewService.followingReviews(cursor);
    }
}
