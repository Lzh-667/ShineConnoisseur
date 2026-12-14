package com.lzh.controller;

import com.lzh.common.Result;
import com.lzh.common.ScrollResult;
import com.lzh.dto.UserDTO;
import com.lzh.service.IReviewService;
import com.lzh.utils.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CommunityHttpTest {
    @Test
    void communityRequiresLoginAndPassesCursor() throws Exception {
        var reviews = mock(IReviewService.class);
        var controller = new CommunityController();
        ReflectionTestUtils.setField(controller, "reviewService", reviews);
        var refresh = new RefreshTokenInterceptor();
        ReflectionTestUtils.setField(refresh, "stringRedisTemplate", mock(StringRedisTemplate.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .addInterceptors(refresh, new LoginInterceptor()).build();
        try {
            mvc.perform(get("/community/following")).andExpect(status().isUnauthorized());
            verifyNoInteractions(reviews);
            var user = new UserDTO();
            user.setId(42L);
            UserHolder.setUser(user);
            when(reviews.followingReviews("next")).thenReturn(Result.ok(new ScrollResult<>(List.of(), false)));
            mvc.perform(get("/community/following").param("cursor", "next"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.hasMore").value(false));
            verify(reviews).followingReviews("next");
            org.junit.jupiter.api.Assertions.assertNull(UserHolder.getUser());
        } finally {
            UserHolder.removeUser();
        }
    }
}
