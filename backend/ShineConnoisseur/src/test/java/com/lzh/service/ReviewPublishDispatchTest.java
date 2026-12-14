package com.lzh.service;

import com.lzh.mapper.ReviewPublishTaskMapper;
import com.lzh.po.ReviewPublishTask;
import com.lzh.po.UserFollow;
import com.lzh.task.ReviewPublishDispatchTask;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReviewPublishDispatchTest {
    @Test
    void fixedUpperBoundAndRelationCursorGenerateExpectedMessages() {
        var mapper = mock(ReviewPublishTaskMapper.class);
        var outbox = mock(MessageOutboxService.class);
        var service = new ReviewPublishDispatchService(mapper, outbox, 2, 1000);
        var task = new ReviewPublishTask();
        task.setId(1L); task.setReviewId(9L); task.setAuthorId(7L);
        task.setUpperFollowId(100L); task.setLastFollowId(5L);
        when(mapper.lockDue(1)).thenReturn(task);
        when(mapper.isVisible(9, 7)).thenReturn(true);
        var first = new UserFollow(); first.setId(20L); first.setUserId(300L);
        var second = new UserFollow(); second.setId(30L); second.setUserId(200L);
        when(mapper.followers(7, 5, 100, 2)).thenReturn(List.of(first, second));
        when(mapper.eligible(7,List.of(20L,30L))).thenReturn(List.of(300L,200L));
        when(mapper.progress(1, 100L, 30, "PENDING", 1000)).thenReturn(1);
        service.processBatch(1);
        verify(mapper, never()).upperBound(anyLong());
        verify(outbox).enqueue(argThat(m -> m.getUserId() == 300 && m.getTargetId() == 9
                && m.getFromUserId() == 7 && m.getType() == 5 && m.getTargetType() == 1), eq("message.review.publish"));
        verify(outbox).enqueue(argThat(m -> m.getUserId() == 200), eq("message.review.publish"));
        verify(mapper).progress(1, 100L, 30, "PENDING", 1000);
    }

    @Test
    void failedTaskDoesNotStopOtherTasksEvenWhenRetryRegistrationFails() {
        var mapper = mock(ReviewPublishTaskMapper.class);
        var service = mock(ReviewPublishDispatchService.class);
        when(mapper.findDue(10)).thenReturn(List.of(1L, 2L));
        doThrow(new IllegalStateException("批次失败")).when(service).processBatch(1L);
        doThrow(new IllegalStateException("重试登记失败")).when(service).retry(eq(1L), any());
        new ReviewPublishDispatchTask(mapper, service, 10).dispatch();
        verify(service).processBatch(2L);
    }

    @Test
    void invalidConfigurationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ReviewPublishDispatchService(null, null, 0, 1000));
        assertThrows(IllegalArgumentException.class, () -> new ReviewPublishDispatchTask(null, null, 0));
    }
}
