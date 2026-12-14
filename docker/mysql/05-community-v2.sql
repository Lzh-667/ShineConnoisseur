USE shineconnoisseur;
-- 第二阶段通知设置；缺少记录按开启处理，不回填历史用户。
CREATE TABLE IF NOT EXISTS user_notification_setting (
  user_id BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  review_publish_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否接收影评首次发布通知',
  create_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  update_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (user_id),
  CONSTRAINT ck_review_publish_enabled CHECK (review_publish_enabled IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户通知设置';

-- 旧数据卷可能未执行过分页索引升级，直接数据库分页必须补齐这两个索引。
SET @community_v2_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'user_follow' AND index_name = 'idx_following_page'),
    'SELECT 1',
    'ALTER TABLE user_follow ADD INDEX idx_following_page (user_id, create_time DESC, id DESC)'
);
PREPARE community_v2_statement FROM @community_v2_ddl;
EXECUTE community_v2_statement;
DEALLOCATE PREPARE community_v2_statement;

SET @community_v2_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'user_follow' AND index_name = 'idx_followers_page'),
    'SELECT 1',
    'ALTER TABLE user_follow ADD INDEX idx_followers_page (follow_user_id, create_time DESC, id DESC)'
);
PREPARE community_v2_statement FROM @community_v2_ddl;
EXECUTE community_v2_statement;
DEALLOCATE PREPARE community_v2_statement;
