package com.lzh.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.UpdateChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lzh.dto.UserDTO;
import com.lzh.po.User;
import com.lzh.po.UserFollow;
import com.lzh.service.IUserService;
import com.lzh.service.VipIdentityService;
import com.lzh.utils.RedisConstants;
import com.lzh.utils.SystemConstants;
import com.lzh.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import com.lzh.service.MessageOutboxService;
import com.lzh.service.CacheAfterCommitService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FollowServiceImplTest {

    @Mock private StringRedisTemplate stringRedisTemplate;
    @Mock private ZSetOperations<String, String> zSetOperations;
    @Mock private IUserService userService;
    @Mock private MessageOutboxService outboxService;
    @Mock private CacheAfterCommitService cacheAfterCommit;
    @Mock private VipIdentityService vipIdentityService;

    @Mock private QueryChainWrapper<UserFollow> followQueryChain;
    @Mock private UpdateChainWrapper<User> userUpdateChain;

    @Spy @InjectMocks
    private FollowServiceImpl followService;

    private MockedStatic<UserHolder> userHolderMock;
    private UserDTO mockUser;

    @BeforeEach
    void setUp() {
        when(stringRedisTemplate.opsForZSet()).thenReturn(zSetOperations);

        mockUser = new UserDTO();
        mockUser.setId(1L);
        mockUser.setNickname("testUser");
        userHolderMock = mockStatic(UserHolder.class);
        userHolderMock.when(UserHolder::getUser).thenReturn(mockUser);

        doReturn(followQueryChain).when(followService).query();
        when(followQueryChain.eq(anyString(), any())).thenReturn(followQueryChain);
        when(followQueryChain.orderByDesc(anyString())).thenReturn(followQueryChain);
        when(followQueryChain.list()).thenReturn(Collections.emptyList());
        when(followQueryChain.exists()).thenReturn(false);

        when(userService.update()).thenReturn(userUpdateChain);
        when(userUpdateChain.setSql(anyString())).thenReturn(userUpdateChain);
        when(userUpdateChain.eq(anyString(), any())).thenReturn(userUpdateChain);
        when(userUpdateChain.gt(anyString(), anyInt())).thenReturn(userUpdateChain);
        when(userUpdateChain.update()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        userHolderMock.close();
    }

    // ==================== 关注与取关 ====================

    @Test
    void follow_self_returnsFail() {
        var result = followService.follow(1L, true);

        assertFalse(result.getSuccess());
        assertEquals("不能关注自己", result.getErrorMsg());
    }

    @Test
    void follow_userNotExists_returnsFail() {
        doReturn(false).when(userService).exists(any(QueryWrapper.class));

        var result = followService.follow(2L, true);

        assertFalse(result.getSuccess());
        assertEquals("用户不存在", result.getErrorMsg());
    }

    @Test
    void follow_duplicate_returnsFail() {
        doReturn(true).when(userService).exists(any(QueryWrapper.class));
        when(followQueryChain.exists()).thenReturn(true);

        var result = followService.follow(2L, true);

        assertFalse(result.getSuccess());
        assertEquals("不能重复关注", result.getErrorMsg());
    }

    @Test
    void follow_success() {
        doReturn(true).when(userService).exists(any(QueryWrapper.class));
        doReturn(true).when(followService).save(any(UserFollow.class));
        User mockUser2 = buildUser(1L);
        User mockFollowed = buildUser(2L);
        doReturn(mockUser2).when(userService).getById(1L);
        doReturn(mockFollowed).when(userService).getById(2L);
        when(zSetOperations.add(anyString(), anyString(), anyDouble())).thenReturn(true);
        when(stringRedisTemplate.expire(anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);

        var result = followService.follow(2L, true);

        assertTrue(result.getSuccess());
        verify(followService).save(any(UserFollow.class));
    }

    @Test
    void unfollow_success() {
        doReturn(true).when(followService).remove(any(QueryWrapper.class));
        when(zSetOperations.remove(anyString(), any())).thenReturn(1L);

        var result = followService.follow(2L, false);

        assertTrue(result.getSuccess());
    }

    @Test
    void relationLookupUsesDatabaseEvenWhenLegacyCacheIsStale() {
        when(followQueryChain.exists()).thenReturn(true);
        assertEquals(true,followService.isFollow(2L).getData());
        when(followQueryChain.exists()).thenReturn(false);
        assertEquals(false,followService.isFollow(2L).getData());
        verify(followQueryChain,times(2)).eq("follow_user_id",2L);
        verify(stringRedisTemplate,never()).hasKey(anyString());
        verify(followQueryChain,never()).list();
    }

    @Test
    void relationshipPagesRetainDatabaseOrderAndTotalWithoutFullRebuild() {
        Page<UserFollow> page=new Page<>(1,10);
        page.setTotal(1001);
        page.setRecords(List.of(buildUserFollow(1L,3L),buildUserFollow(1L,2L)));
        when(followQueryChain.page(any(Page.class))).thenReturn(page);
        when(userService.listByIds(anyList())).thenReturn(List.of(buildUser(2L),buildUser(3L)));
        var result=(com.lzh.common.PageResult<UserDTO>)followService.getFollowingList(1).getData();
        assertEquals(1001,result.getTotal());
        assertEquals(List.of(3L,2L),result.getRecords().stream().map(UserDTO::getId).toList());
        verify(followQueryChain).orderByDesc("create_time");
        verify(followQueryChain).orderByDesc("id");
        verify(followQueryChain,never()).list();
        verify(zSetOperations,never()).add(anyString(),anyString(),anyDouble());
    }

    @Test
    void outOfRangeDatabasePagePreservesTotal() {
        Page<UserFollow> page=new Page<>(3,10);
        page.setTotal(15); page.setRecords(List.of());
        when(followQueryChain.page(any(Page.class))).thenReturn(page);
        var result=(com.lzh.common.PageResult<?>)followService.getFollowerList(3).getData();
        assertEquals(15,result.getTotal()); assertTrue(result.getRecords().isEmpty());
    }

    // ==================== 辅助方法 ====================

    private User buildUser(Long id) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setNickname("nick" + id);
        user.setStatus(SystemConstants.USER_STATUS_NORMAL);
        return user;
    }

    private UserFollow buildUserFollow(Long userId, Long followUserId) {
        UserFollow uf = new UserFollow();
        uf.setUserId(userId);
        uf.setFollowUserId(followUserId);
        uf.setCreateTime(LocalDateTime.now());
        return uf;
    }

}
