package com.lzh.controller.admin;

import com.lzh.common.Result;
import com.lzh.common.ScrollResult;
import com.lzh.mapper.CommunityDiagnosticsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admins/community")
public class AdminCommunityController {
    private final CommunityDiagnosticsMapper mapper;

    @GetMapping("/publish-tasks")
    public Result tasks(@RequestParam(defaultValue="PENDING") String status,
            @RequestParam(defaultValue="0") long afterId,@RequestParam(defaultValue="20") int limit) {
        if (!Set.of("PENDING","DONE","CANCELLED").contains(status) || afterId<0 || limit<1 || limit>100)
            return Result.fail("分页或状态参数不合法");
        var rows=mapper.tasks(status,afterId,limit+1);
        boolean more=rows.size()>limit;
        var page=more ? rows.subList(0,limit) : rows;
        return Result.ok(new ScrollResult<>(page,more,more ? page.getLast().getId().toString() : null));
    }

    @GetMapping("/publish-tasks/{id}")
    public Result task(@PathVariable long id) {
        if (id<1) return Result.fail("任务 ID 不合法");
        var task=mapper.task(id);
        return task==null ? Result.fail("任务不存在") : Result.ok(task);
    }

    @GetMapping("/dispatch-status")
    public Result status() { return Result.ok(mapper.summary()); }
}
