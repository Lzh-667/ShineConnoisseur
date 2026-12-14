package com.lzh.community;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.lzh.config.MybatisConfig;
import com.lzh.dto.UserDTO;
import com.lzh.mapper.*;
import com.lzh.po.User;
import com.lzh.service.*;
import com.lzh.service.impl.FollowServiceImpl;
import com.lzh.utils.UserHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 显式运行；会关闭 26379 的专用 Redis，不能指向应用环境。 */
@EnabledIfSystemProperty(named="community.integration",matches="true")
class CommunityRedisAvailabilityTest {
    @Test void realRedisShutdownDoesNotChangeDatabaseRelationshipReads() throws Exception {
        var ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:23306/shine_message_it?rewriteBatchedStatements=true","message_it","message_it_only");
        var jdbc=new JdbcTemplate(ds);
        assertEquals("shine_message_it",jdbc.queryForObject("SELECT DATABASE()",String.class));
        var config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);config.addMapper(FollowMapper.class);
        var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);
        factory.setPlugins(new MybatisConfig().mybatisPlusInterceptor());
        var sessions=new SqlSessionTemplate(factory.getObject());
        var service=new FollowServiceImpl();
        ReflectionTestUtils.setField(service,"baseMapper",sessions.getMapper(FollowMapper.class));
        var users=mock(IUserService.class);
        when(users.listByIds(org.mockito.ArgumentMatchers.anyCollection())).thenAnswer(call ->
                ((Collection<Long>)call.getArgument(0)).stream().map(id->{var u=new User();u.setId(id);return u;}).toList());
        ReflectionTestUtils.setField(service,"userService",users);
        ReflectionTestUtils.setField(service,"vipIdentityService",mock(VipIdentityService.class));
        var user=new UserDTO();user.setId(900000L);UserHolder.setUser(user);
        var client=LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(500)).shutdownTimeout(Duration.ZERO).build();
        var redisFactory=new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1",26379),client);
        redisFactory.afterPropertiesSet();redisFactory.start();
        var redis=new StringRedisTemplate(redisFactory);
        var report=new StringBuilder("关系读取隔离容量对照；单次样本耗时不是吞吐保证。\n");
        try {
            assertEquals("PONG",redis.getConnectionFactory().getConnection().ping());
            for(int size:new int[]{1000,10000,50000}) {
                jdbc.update("DELETE FROM user_follow WHERE user_id=900000");
                var values=new ArrayList<Object[]>();
                for(int i=1;i<=size;i++) values.add(new Object[]{900000,900000+i});
                new TransactionTemplate(new DataSourceTransactionManager(ds)).executeWithoutResult(s ->
                        jdbc.batchUpdate("INSERT INTO user_follow(user_id,follow_user_id,create_time) VALUES(?,?,'2026-12-09 12:00:00')",values));
                long started=System.nanoTime();
                var page=(com.lzh.common.PageResult<UserDTO>)service.getFollowingList(1).getData();
                long elapsed=System.nanoTime()-started;
                assertEquals(size,page.getTotal());assertEquals(10,page.getRecords().size());
                assertEquals(900000L+size,page.getRecords().getFirst().getId());
                assertEquals(true,service.isFollow(900001L).getData());
                report.append("关系数=").append(size).append(" 数据库首屏毫秒=").append(elapsed/1_000_000.0).append('\n');
                if(size==1000) {
                    started=System.nanoTime();
                    for(int i=1;i<=size;i++) redis.opsForZSet().add("community:capacity",Integer.toString(900000+i),1);
                    redis.expire("community:capacity",Duration.ofMinutes(1));
                    report.append("旧式全量逐项重建1000条缓存毫秒=").append((System.nanoTime()-started)/1_000_000.0).append('\n');
                }
            }
            try(var readers=java.util.concurrent.Executors.newFixedThreadPool(4)) {
                var work=new ArrayList<java.util.concurrent.Callable<Long>>();
                for(int i=0;i<40;i++) work.add(()->{
                    var viewer=new UserDTO();viewer.setId(900000L);UserHolder.setUser(viewer);
                    try {
                        long start=System.nanoTime();
                        var page=(com.lzh.common.PageResult<?>)service.getFollowingList(1).getData();
                        assertEquals(50000,page.getTotal());assertEquals(10,page.getRecords().size());
                        return System.nanoTime()-start;
                    } finally {UserHolder.removeUser();}
                });
                var elapsed=new ArrayList<Long>();long started=System.nanoTime();
                for(var future:readers.invokeAll(work)) elapsed.add(future.get());
                elapsed.sort(Long::compareTo);
                report.append("5万关系，4线程40次服务层真实数据库查询：P50毫秒=")
                        .append(elapsed.get(19)/1_000_000.0).append(" P95毫秒=")
                        .append(elapsed.get(37)/1_000_000.0).append(" 总耗时毫秒=")
                        .append((System.nanoTime()-started)/1_000_000.0).append('\n');
            }
            var streamMapper=mock(NotificationStreamMapper.class);
            when(streamMapper.active(900000)).thenReturn(true);
            when(streamMapper.state(900000)).thenReturn(Map.of("lastMessageId",5L,"unreadCount",1L));
            var streams=new NotificationStreamService(streamMapper,redis);
            redis.opsForHash().put("login:token:isolated-test","id","900000");
            for(int i=0;i<3;i++) streams.connect(900000,"isolated-test");
            streams.publish();
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->streams.connect(900000,"overflow"));
            redis.delete("login:token:isolated-test");streams.publish();
            assertDoesNotThrow(()->streams.connect(900000,"revoked"));
            try {
                redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) connection ->
                        connection.execute("SHUTDOWN","NOSAVE".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            } catch(RuntimeException expected) { /* 服务关闭连接后，客户端可能报告断开。 */ }
            assertThrows(RuntimeException.class,()->redis.opsForValue().get("outage-check"));
            assertEquals(true,service.isFollow(900001L).getData());
            assertEquals(10,((com.lzh.common.PageResult<?>)service.getFollowingList(1).getData()).getRecords().size());
            report.append("真实隔离 Redis 已关闭；关系分页与存在性查询继续成功。\n");
            Files.writeString(Path.of("target/community-capacity.txt"),report);
        } finally {
            redisFactory.destroy();UserHolder.removeUser();
            jdbc.update("DELETE FROM user_follow WHERE user_id=900000");
        }
    }
}
