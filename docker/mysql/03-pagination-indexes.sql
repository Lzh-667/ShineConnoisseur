-- 为 MySQL 8 增量添加分页索引，可重复执行；已有数据库也需要执行此脚本。
USE shineconnoisseur;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'review_comment' AND index_name = 'idx_comment_root_seek'),
    'SELECT 1',
    'ALTER TABLE `review_comment` ADD INDEX `idx_comment_root_seek` (review_id, status, reply_user_id, like_count DESC, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'review_comment' AND index_name = 'idx_comment_child_seek'),
    'SELECT 1',
    'ALTER TABLE `review_comment` ADD INDEX `idx_comment_child_seek` (root_id, status, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'review_comment' AND index_name = 'idx_comment_user_seek'),
    'SELECT 1',
    'ALTER TABLE `review_comment` ADD INDEX `idx_comment_user_seek` (user_id, status, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'review' AND index_name = 'idx_review_user_seek'),
    'SELECT 1',
    'ALTER TABLE `review` ADD INDEX `idx_review_user_seek` (user_id, status, like_count DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'review' AND index_name = 'idx_review_movie_page'),
    'SELECT 1',
    'ALTER TABLE `review` ADD INDEX `idx_review_movie_page` (movie_id, status, like_count DESC, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'review' AND index_name = 'idx_review_sync_seek'),
    'SELECT 1',
    'ALTER TABLE `review` ADD INDEX `idx_review_sync_seek` (update_time, id)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'message' AND index_name = 'idx_message_user_page'),
    'SELECT 1',
    'ALTER TABLE `message` ADD INDEX `idx_message_user_page` (user_id, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'message' AND index_name = 'idx_message_type_page'),
    'SELECT 1',
    'ALTER TABLE `message` ADD INDEX `idx_message_type_page` (user_id, type, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'movie_favorite' AND index_name = 'idx_favorite_user_page'),
    'SELECT 1',
    'ALTER TABLE `movie_favorite` ADD INDEX `idx_favorite_user_page` (user_id, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'user_follow' AND index_name = 'idx_following_page'),
    'SELECT 1',
    'ALTER TABLE `user_follow` ADD INDEX `idx_following_page` (user_id, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

SET @pagination_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'user_follow' AND index_name = 'idx_followers_page'),
    'SELECT 1',
    'ALTER TABLE `user_follow` ADD INDEX `idx_followers_page` (follow_user_id, create_time DESC, id DESC)'
);
PREPARE pagination_statement FROM @pagination_ddl;
EXECUTE pagination_statement;
DEALLOCATE PREPARE pagination_statement;

