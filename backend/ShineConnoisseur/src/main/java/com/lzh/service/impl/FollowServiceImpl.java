package com.lzh.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lzh.utils.Pagination;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lzh.common.BusinessException;
import com.lzh.common.PageResult;
import com.lzh.common.Result;
import com.lzh.dto.MessageDTO;
import com.lzh.dto.UserDTO;
import com.lzh.mapper.FollowMapper;
import com.lzh.po.User;
import com.lzh.po.UserFollow;
import com.lzh.service.IFollowService;
import com.lzh.service.IUserService;
import com.lzh.service.VipIdentityService;
import com.lzh.service.CacheAfterCommitService;
import com.lzh.utils.RedisConstants;
import com.lzh.utils.SystemConstants;
import com.lzh.utils.UserHolder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import com.lzh.service.MessageOutboxService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, UserFollow> implements IFollowService {

    @Resource
    private IUserService userService;
    @Resource
    private MessageOutboxService outboxService;
    @Resource
    private VipIdentityService vipIdentityService;
    @Resource
    private CacheAfterCommitService cacheAfterCommit;
    @Override
    public Result getFollowerList(Integer current) {
        return relationshipPage(current, true);
    }

    @Override
    public Result getFollowingList(Integer current) {
        return relationshipPage(current, false);
    }

    /** 关系分页直接读取有索引的数据库，避免完整缓存回填及并列排序不一致。 */
    private Result relationshipPage(Integer current, boolean followers) {
        current = Pagination.current(current);
        Long userId = UserHolder.getUser().getId();
        Page<UserFollow> page = query()
                .eq(followers ? "follow_user_id" : "user_id", userId)
                .orderByDesc("create_time").orderByDesc("id")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Long> ids = page.getRecords().stream()
                .map(f -> followers ? f.getUserId() : f.getFollowUserId()).toList();
        return Result.ok(new PageResult<>(page.getTotal(), ids.isEmpty() ? List.of() : getUserDTOS(ids)));
    }
    private List<UserDTO> getUserDTOS(List<Long> ids) {
        List<User> users = userService.listByIds(ids);
        Map<Long, UserDTO> map = users.stream()
                .collect(Collectors.toMap(
                        User::getId,
                        user -> BeanUtil.copyProperties(user, UserDTO.class),
                        (existing, replacement) -> existing  // 遇到重复 key，保留第一个
                ));

        List<UserDTO> result = ids.stream()
                .map(map::get)
                .filter(Objects::nonNull) // 排除关注关系存在，但用户已被删除的脏数据
                .toList();
        vipIdentityService.enrich(result);
        return result;
    }
    @Transactional
    @Override
    public Result follow(Long id, Boolean isFollow) {
        // 1. 获取当前用户id并判断是否为自己
        Long userId = UserHolder.getUser().getId();
        if (userId.equals(id)) {
            return Result.fail("不能关注自己");
        }
        // 2. 判断关注还是取关
        if (isFollow) {
            // 防止关注不存在的用户
            if (!userService.exists(new QueryWrapper<User>().eq("id", id).eq("status", SystemConstants.USER_STATUS_NORMAL))) {
                return Result.fail("用户不存在");
            }
            // 防止重复关注
            boolean exist = query()
                    .eq("user_id", userId)
                    .eq("follow_user_id", id)
                    .exists();
            if (exist) {
                return Result.fail("不能重复关注");
            }
            // 3.1. 关注，新增数据
            UserFollow userFollow = new UserFollow();
            userFollow.setUserId(userId);
            userFollow.setFollowUserId(id);
            boolean isSuccess = save(userFollow);

            if (isSuccess) {
                // 增加关注者的关注数和被关注者的粉丝数
                boolean isSuccess1 =userService.update()
                        .setSql("following_count=following_count+1")
                        .eq("id", userId)
                        .update();
                boolean isSuccess2 =userService.update()
                        .setSql("follower_count=follower_count+1")
                        .eq("id", id)
                        .update();
                if(!isSuccess1||!isSuccess2){
                     throw new BusinessException("关注失败");
                }
                log.info("关注成功");
                // 发送关注消息（与业务同事务写入 Outbox）
                MessageDTO dto = new MessageDTO();
                dto.setUserId(id);
                dto.setFromUserId(userId);
                dto.setType(SystemConstants.MESSAGE_TYPE_FOLLOW);
                dto.setTargetType(SystemConstants.MESSAGE_TARGET_USER);
                dto.setTargetId(userId);
                dto.setContent("用户" + userService.getById(userId).getNickname() + "关注了你");
                outboxService.enqueue(dto, "message.follow");
                // 提交后删除双方列表缓存，下次读取时从已提交的数据库状态重建。
                cacheAfterCommit.evict("关注关系变更",
                        RedisConstants.FOLLOWER_KEY + id,
                        RedisConstants.FOLLOWING_KEY + userId);
            }
            else{
                log.info("关注失败");
                return Result.fail("关注失败");
            }
        } else {
            // 3.2. 取关，删除数据
            boolean isSuccess = remove(new QueryWrapper<UserFollow>()
                    .eq("user_id", userId)
                    .eq("follow_user_id", id));
            if (isSuccess) {
                // 减少关注者的关注数和被关注者的粉丝数
                boolean isSuccess1 =userService.update()
                        .setSql("following_count=following_count-1")
                        .gt("following_count", 0)
                        .eq("id", userId)
                        .update();
                boolean isSuccess2 =userService.update()
                        .setSql("follower_count=follower_count-1")
                        .gt("follower_count", 0)
                        .eq("id", id)
                        .update();
                if(!isSuccess1||!isSuccess2){
                    throw new BusinessException("取关失败");
                }
                log.info("取关成功");
                cacheAfterCommit.evict("关注关系变更",
                        RedisConstants.FOLLOWER_KEY + id,
                        RedisConstants.FOLLOWING_KEY + userId);
            }
            else{
                log.info("取关失败");
                return Result.fail("取关失败");
            }
        }
        return Result.ok();
    }
    @Override
    public Result isFollow(Long id) {
        Long userId = UserHolder.getUser().getId();
        return Result.ok(query().eq("user_id", userId).eq("follow_user_id", id).exists());
    }
}
