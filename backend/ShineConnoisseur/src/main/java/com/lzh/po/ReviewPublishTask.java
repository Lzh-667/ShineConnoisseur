package com.lzh.po;

import lombok.Data;

/** 首次发布影评后，逐批生成粉丝通知的持久化进度。 */
@Data
public class ReviewPublishTask {
    private Long id;
    private Long reviewId;
    private Long authorId;
    private Long upperFollowId;
    private Long lastFollowId;
    private String status;
    private Integer attempts;
    private java.time.LocalDateTime nextAttemptAt;
    private String lastError;
    private java.time.LocalDateTime createdAt;
    private java.time.LocalDateTime updatedAt;
}
