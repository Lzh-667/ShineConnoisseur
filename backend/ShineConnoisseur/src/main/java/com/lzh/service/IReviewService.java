package com.lzh.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lzh.common.Result;
import com.lzh.dto.ReviewDTO;
import com.lzh.po.Review;

public interface IReviewService extends IService<Review> {
    Result followingReviews(String cursor);

    Result publishReview(ReviewDTO reviewDTO,Long movieId);

    Result listReview(Long movieId, Integer current);

    Result myReviews(Integer current);

    Result getUserReviews(Long userId, Integer current);

    Result likeReview(Long reviewId);

    Result updateReview(Long reviewId, ReviewDTO reviewDTO);

    Result deleteReview(Long reviewId);

    Result getReviewDetail(Long reviewId);

    Result hotReviews(Integer current);

    void updateHotReviewCache();

    Result searchReviews(String keyword, Integer current, Integer spoiler);
    Result myReviewsCursor(String cursor);
    Result getUserReviewsCursor(Long userId, String cursor);
}
