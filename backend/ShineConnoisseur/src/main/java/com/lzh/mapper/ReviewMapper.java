package com.lzh.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lzh.po.Review;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface ReviewMapper extends BaseMapper<Review> {

    /** 查询条件和排序由服务端构造，参数由 MyBatis 绑定。 */
    @Select("SELECT review.* FROM review ${ew.customSqlSegment} LIMIT #{limit}")
    java.util.List<Review> selectFollowing(
            @Param("ew") com.baomidou.mybatisplus.core.conditions.Wrapper<Review> wrapper,
            @Param("limit") int limit);

    /** 排除已评价电影时包含已删除、已封禁影评；这些评分不参与偏好计算。 */
    @Select("SELECT DISTINCT movie_id FROM review WHERE user_id = #{userId}")
    java.util.List<Long> selectHistoricalMovieIds(@Param("userId") Long userId);

    @Select("SELECT * FROM review WHERE status IN (1, 2) ORDER BY create_time DESC, id DESC")
    IPage<Review> selectAdminPage(Page<Review> page);

    @Select("""
    SELECT *
    FROM review
    WHERE user_id = #{userId}
    AND movie_id = #{movieId}
""")
    Review selectWithDeleted(
            @Param("userId") Long userId,
            @Param("movieId") Long movieId
    );

    @Update("""
    UPDATE review
    SET status = 1,
        title = #{review.title},
        content = #{review.content},
        rating = #{review.rating},
        spoiler = #{review.spoiler},
        update_time = NOW()
    WHERE id = #{review.id}
      AND status = 0
""")
    boolean restoreReview(@Param("review") Review review);
}
