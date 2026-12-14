package com.lzh.service;

import com.lzh.dto.MessageDTO;
import com.lzh.mapper.ReviewPublishTaskMapper;
import com.lzh.po.UserFollow;
import com.lzh.utils.SystemConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class ReviewPublishDispatchService {
    private final ReviewPublishTaskMapper mapper;
    private final MessageOutboxService outbox;
    private final int batchSize;
    private final long pollDelayMs;

    public ReviewPublishDispatchService(ReviewPublishTaskMapper mapper, MessageOutboxService outbox,
            @Value("${community.publish.batch-size:200}") int batchSize,
            @Value("${community.publish.poll-delay-ms:1000}") long pollDelayMs) {
        if (batchSize < 1 || batchSize > 1000 || pollDelayMs < 1) {
            throw new IllegalArgumentException("社区分发批量应为 1 至 1000，轮询间隔必须为正数");
        }
        this.mapper = mapper;
        this.outbox = outbox;
        this.batchSize = batchSize;
        this.pollDelayMs = pollDelayMs;
    }

    /** 必须参与发布事务，登记失败时一起回滚影评。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(long reviewId, long authorId) {
        if (mapper.insert(reviewId, authorId) != 1) throw new IllegalStateException("登记影评分发任务失败");
    }

    @Transactional
    public void processBatch(long id) {
        var task = mapper.lockDue(id);
        if (task == null) return;
        if (!mapper.isVisible(task.getReviewId(), task.getAuthorId())) {
            progress(id, task.getUpperFollowId(), task.getLastFollowId(), "CANCELLED");
            return;
        }
        long upper = task.getUpperFollowId() == null ? mapper.upperBound(task.getAuthorId()) : task.getUpperFollowId();
        List<UserFollow> followers = mapper.followers(task.getAuthorId(), task.getLastFollowId(), upper, batchSize);
        List<Long> recipients = followers.isEmpty() ? List.of()
                : mapper.eligible(task.getAuthorId(), followers.stream().map(UserFollow::getId).toList());
        for (Long recipient : recipients) {
            MessageDTO dto = new MessageDTO();
            dto.setUserId(recipient);
            dto.setFromUserId(task.getAuthorId());
            dto.setType(SystemConstants.MESSAGE_TYPE_REVIEW_PUBLISH);
            dto.setTargetType(SystemConstants.MESSAGE_TARGET_REVIEW);
            dto.setTargetId(task.getReviewId());
            dto.setContent("你关注的用户发布了新影评");
            outbox.enqueue(dto, "message.review.publish");
        }
        long after = followers.isEmpty() ? upper : followers.getLast().getId();
        boolean done = followers.size() < batchSize || after >= upper;
        progress(id, upper, after, done ? "DONE" : "PENDING");
    }

    private void progress(long id, Long upper, long after, String status) {
        if (mapper.progress(id, upper, after, status, pollDelayMs) != 1) {
            throw new IllegalStateException("保存影评分发进度失败");
        }
    }

    /** 调用方在批次回滚后通过代理开启独立事务登记失败。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void retry(long id, Exception error) {
        String summary = error.getClass().getSimpleName();
        mapper.retry(id, summary.substring(0, Math.min(1000, summary.length())));
    }
}
