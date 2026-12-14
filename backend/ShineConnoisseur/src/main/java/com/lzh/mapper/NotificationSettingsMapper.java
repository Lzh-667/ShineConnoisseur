package com.lzh.mapper;

import org.apache.ibatis.annotations.*;

public interface NotificationSettingsMapper {
    @Select("SELECT review_publish_enabled FROM user_notification_setting WHERE user_id=#{userId}")
    Boolean enabled(@Param("userId") long userId);

    @Insert("""
        INSERT INTO user_notification_setting(user_id,review_publish_enabled) VALUES(#{userId},#{enabled})
        ON DUPLICATE KEY UPDATE review_publish_enabled=#{enabled},update_time=NOW(6)
        """)
    int save(@Param("userId") long userId, @Param("enabled") boolean enabled);
}
