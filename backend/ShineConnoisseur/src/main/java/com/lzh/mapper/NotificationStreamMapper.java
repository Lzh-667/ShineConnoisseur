package com.lzh.mapper;

import org.apache.ibatis.annotations.*;
import java.util.Map;

public interface NotificationStreamMapper {
    @Select("""
        SELECT GREATEST(
          COALESCE((SELECT MAX(id) FROM message WHERE user_id=#{userId} AND status=0),0),
          COALESCE((SELECT MAX(id) FROM message WHERE user_id=#{userId} AND status=1),0)) AS lastMessageId,
          (SELECT COUNT(*) FROM message WHERE user_id=#{userId} AND status=0) AS unreadCount
        """)
    Map<String,Object> state(@Param("userId") long userId);

    @Select("SELECT EXISTS(SELECT 1 FROM user WHERE id=#{userId} AND status=1)")
    boolean active(@Param("userId") long userId);
}
