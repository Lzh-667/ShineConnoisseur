-- 新数据卷的社区初始化；已有数据库使用 migrate_community.sql。
USE shineconnoisseur;
CREATE TABLE IF NOT EXISTS review_publish_task (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '分发任务ID',
    review_id BIGINT UNSIGNED NOT NULL COMMENT '首次发布的影评ID',
    author_id BIGINT UNSIGNED NOT NULL COMMENT '作者ID',
    upper_follow_id BIGINT UNSIGNED DEFAULT NULL COMMENT '固定的关注关系ID上界',
    last_follow_id BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已提交的关注关系游标',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待处理 DONE已生成通知 CANCELLED已取消',
    attempts INT NOT NULL DEFAULT 0 COMMENT '连续失败次数',
    next_attempt_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '下次处理时间',
    last_error VARCHAR(1000) DEFAULT NULL COMMENT '最近异常类型',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '任务创建时间',
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '最近更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_publish (review_id),
    KEY idx_review_publish_due (status, next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='影评首次发布通知分发任务';

-- 分发按关系ID滚动读取，避免扫描后再按ID排序。
SET @community_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'user_follow' AND index_name = 'idx_followers_dispatch'),
    'SELECT 1',
    'ALTER TABLE user_follow ADD INDEX idx_followers_dispatch (follow_user_id, id)'
);
PREPARE community_statement FROM @community_ddl;
EXECUTE community_statement;
DEALLOCATE PREPARE community_statement;
