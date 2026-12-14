-- 第二阶段通知设置；缺少记录按开启处理，不回填历史用户。
CREATE TABLE IF NOT EXISTS user_notification_setting (
  user_id BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  review_publish_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否接收影评首次发布通知',
  create_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  update_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (user_id),
  CONSTRAINT ck_review_publish_enabled CHECK (review_publish_enabled IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户通知设置';
