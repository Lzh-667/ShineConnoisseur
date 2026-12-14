package com.lzh.task;

import com.lzh.mapper.ReviewPublishTaskMapper;
import com.lzh.service.ReviewPublishDispatchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(prefix="community.publish",name="enabled",havingValue="true",matchIfMissing=true)
public class ReviewPublishDispatchTask {
    private final ReviewPublishTaskMapper mapper;
    private final ReviewPublishDispatchService service;
    private final int taskLimit;

    public ReviewPublishDispatchTask(ReviewPublishTaskMapper mapper, ReviewPublishDispatchService service,
            @Value("${community.publish.task-limit:10}") int taskLimit) {
        if (taskLimit < 1 || taskLimit > 100) throw new IllegalArgumentException("社区每轮任务数应为 1 至 100");
        this.mapper = mapper;
        this.service = service;
        this.taskLimit = taskLimit;
    }

    @Scheduled(scheduler = "communityPublishScheduler", fixedDelayString = "${community.publish.poll-delay-ms:1000}",
            initialDelayString = "${community.publish.initial-delay-ms:10000}")
    public void dispatch() {
        for (Long id : mapper.findDue(taskLimit)) {
            try {
                service.processBatch(id);
            } catch (Exception e) {
                log.error("影评分发批次失败: taskId={}", id, e);
                try {
                    service.retry(id, e);
                } catch (Exception retryError) {
                    log.error("影评分发重试登记失败，保留任务等待后续轮询: taskId={}", id, retryError);
                }
            }
        }
    }
}
