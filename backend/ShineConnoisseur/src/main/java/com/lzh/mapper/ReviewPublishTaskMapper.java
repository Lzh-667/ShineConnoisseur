package com.lzh.mapper;

import com.lzh.po.ReviewPublishTask;
import org.apache.ibatis.annotations.*;
import java.util.List;

public interface ReviewPublishTaskMapper {
    @Insert("INSERT INTO review_publish_task(review_id, author_id) VALUES(#{reviewId}, #{authorId})")
    int insert(@Param("reviewId") long reviewId, @Param("authorId") long authorId);

    @Select("""
        SELECT id FROM review_publish_task
        WHERE status = 'PENDING' AND next_attempt_at <= NOW(6)
        ORDER BY next_attempt_at, id LIMIT #{limit}
        """)
    List<Long> findDue(@Param("limit") int limit);

    @Select("""
        SELECT id, review_id, author_id, upper_follow_id, last_follow_id, status, attempts
        FROM review_publish_task
        WHERE id = #{id} AND status = 'PENDING' AND next_attempt_at <= NOW(6)
        FOR UPDATE SKIP LOCKED
        """)
    ReviewPublishTask lockDue(@Param("id") long id);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM review r
          JOIN user u ON u.id = r.user_id AND u.status = 1
          JOIN movie m ON m.id = r.movie_id AND m.status = 1
          WHERE r.id = #{reviewId} AND r.user_id = #{authorId} AND r.status = 1)
        """)
    boolean isVisible(@Param("reviewId") long reviewId, @Param("authorId") long authorId);

    @Select("SELECT COALESCE(MAX(id), 0) FROM user_follow WHERE follow_user_id = #{authorId}")
    long upperBound(@Param("authorId") long authorId);

    /** 以关系 ID 推进，避免将用户 ID 当成关系游标。 */
    @Select("""
        SELECT f.id, f.user_id FROM user_follow f
        WHERE f.follow_user_id = #{authorId}
          AND f.id > #{after} AND f.id <= #{upper}
        ORDER BY f.id LIMIT #{limit}
        """)
    List<com.lzh.po.UserFollow> followers(@Param("authorId") long authorId,
            @Param("after") long after, @Param("upper") long upper, @Param("limit") int limit);

    /** 在原始关系页内批量复核资格；零接收者也不能阻止游标推进。 */
    @Select("""
        <script>
        SELECT f.user_id FROM user_follow f JOIN user u ON u.id=f.user_id AND u.status=1
        LEFT JOIN user_notification_setting s ON s.user_id=f.user_id
        WHERE f.follow_user_id=#{authorId} AND f.user_id &lt;&gt; #{authorId}
          AND COALESCE(s.review_publish_enabled,1)=1 AND f.id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        </script>
        """)
    List<Long> eligible(@Param("authorId") long authorId, @Param("ids") List<Long> ids);

    @Update("""
        UPDATE review_publish_task SET upper_follow_id = #{upper}, last_follow_id = #{after},
          status = #{status}, attempts = 0, last_error = NULL,
          next_attempt_at = TIMESTAMPADD(MICROSECOND, #{delayMs} * 1000, NOW(6))
        WHERE id = #{id} AND status = 'PENDING'
        """)
    int progress(@Param("id") long id, @Param("upper") Long upper, @Param("after") long after,
            @Param("status") String status, @Param("delayMs") long delayMs);

    /** 仅修改重试信息，迟到的失败登记不能回退游标或覆盖终态。 */
    @Update("""
        UPDATE review_publish_task SET
          next_attempt_at = TIMESTAMPADD(SECOND, LEAST(300, POW(2, LEAST(attempts + 1, 9))), NOW(6)),
          attempts = LEAST(attempts + 1, 1000000), last_error = #{error}
        WHERE id = #{id} AND status = 'PENDING'
        """)
    int retry(@Param("id") long id, @Param("error") String error);
}
