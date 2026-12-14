package com.lzh.mapper;

import com.lzh.po.ReviewPublishTask;
import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

public interface CommunityDiagnosticsMapper {
    @Select("""
        SELECT id,review_id,author_id,upper_follow_id,last_follow_id,status,attempts,
          next_attempt_at,last_error,created_at,updated_at FROM review_publish_task
        WHERE status=#{status} AND id > #{afterId} ORDER BY id LIMIT #{limit}
        """)
    @Lang(org.apache.ibatis.scripting.xmltags.XMLLanguageDriver.class)
    List<ReviewPublishTask> tasks(@Param("status") String status,@Param("afterId") long afterId,@Param("limit") int limit);

    @Select("SELECT id,review_id,author_id,upper_follow_id,last_follow_id,status,attempts,next_attempt_at,last_error,created_at,updated_at FROM review_publish_task WHERE id=#{id}")
    ReviewPublishTask task(@Param("id") long id);

    @Select("""
        SELECT NOW(6) AS sampledAt,
        (SELECT COUNT(*) FROM review_publish_task WHERE status='PENDING') AS pendingTasks,
        (SELECT MIN(created_at) FROM review_publish_task WHERE status='PENDING') AS oldestPendingAt,
        (SELECT COUNT(*) FROM review_publish_task WHERE status='PENDING' AND next_attempt_at <= NOW(6)) AS dueTasks,
        (SELECT COUNT(*) FROM message_outbox WHERE status='PENDING') AS pendingOutbox,
        (SELECT COUNT(*) FROM message_failure WHERE status='READY') AS readyFailures,
        (SELECT COUNT(*) FROM message_failure WHERE status='INVALID') AS invalidFailures
        """)
    Map<String,Object> summary();
}
