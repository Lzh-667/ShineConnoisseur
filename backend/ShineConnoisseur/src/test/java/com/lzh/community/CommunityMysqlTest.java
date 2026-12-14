package com.lzh.community;

import com.baomidou.mybatisplus.extension.conditions.update.UpdateChainWrapper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lzh.common.BusinessException;
import com.lzh.common.ScrollResult;
import com.lzh.dto.ReviewDTO;
import com.lzh.dto.UserDTO;
import com.lzh.mapper.*;
import com.lzh.po.*;
import com.lzh.repository.ReviewSearchRepository;
import com.lzh.service.*;
import com.lzh.service.impl.MessageOutboxServiceImpl;
import com.lzh.service.impl.ReviewServiceImpl;
import com.lzh.utils.SeekCursor;
import com.lzh.utils.UserHolder;
import com.lzh.vo.ReviewVO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 仅操作 docker/compose.message-it.yml 的隔离库，显式启用后运行。 */
@EnabledIfSystemProperty(named = "community.integration", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommunityMysqlTest {
    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Transactions {}

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager tx;
    private AnnotationConfigApplicationContext context;
    private ReviewPublishDispatchService dispatch;
    private ReviewPublishTaskMapper tasks;
    private ReviewMapper reviews;
    private IReviewService service;

    @BeforeAll
    void connect() throws Exception {
        dataSource = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:23306/shine_message_it?useUnicode=true&characterEncoding=utf8&rewriteBatchedStatements=true",
                "message_it", "message_it_only");
        jdbc = new JdbcTemplate(dataSource);
        assertEquals("shine_message_it", jdbc.queryForObject("SELECT DATABASE()", String.class));
        // 用户和电影仅保留本链路需要的测试列；影评、关系与消息使用正式 DDL。
        jdbc.execute("CREATE TABLE IF NOT EXISTS user (id BIGINT UNSIGNED PRIMARY KEY, status INT DEFAULT 1, review_count INT DEFAULT 0)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS movie (id BIGINT UNSIGNED PRIMARY KEY, status INT DEFAULT 1, rating_sum INT DEFAULT 0, rating_count INT DEFAULT 0)");
        for (String name : List.of("review", "user_follow", "message")) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name=?", Integer.class, name) == 0) {
                script("db/create_" + name + ".sql");
            }
        }
        script("db/migrate_message_outbox.sql");
        script("db/migrate_community.sql");
        script("db/migrate_community.sql");
        script("db/migrate_community_v2.sql");
        script("db/migrate_community_v2.sql");
        tx = new DataSourceTransactionManager(dataSource);
        var config = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        // Mapper 注册时即会初始化表信息，必须提前设置正式的时间填充器。
        var global = com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.getGlobalConfig(config);
        global.setMetaObjectHandler(new com.lzh.config.MyMetaObjectHandler());
        config.addMapper(ReviewPublishTaskMapper.class);
        config.addMapper(ReviewMapper.class);
        config.addMapper(MessageOutboxMapper.class);
        config.addMapper(NotificationSettingsMapper.class);
        config.addMapper(CommunityDiagnosticsMapper.class);
        config.addMapper(NotificationStreamMapper.class);
        config.addMapper(FollowMapper.class);
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource); factory.setConfiguration(config);
        factory.setGlobalConfig(global);
        factory.setPlugins(new com.lzh.config.MybatisConfig().mybatisPlusInterceptor());
        var sessions = new SqlSessionTemplate(factory.getObject());
        tasks = sessions.getMapper(ReviewPublishTaskMapper.class);
        reviews = sessions.getMapper(ReviewMapper.class);
        context = new AnnotationConfigApplicationContext();
        context.register(Transactions.class, ReviewServiceImpl.class, MessageOutboxServiceImpl.class);
        context.register(com.lzh.service.impl.FollowServiceImpl.class);
        context.registerBean(DataSourceTransactionManager.class, () -> tx);
        context.registerBean(ObjectMapper.class, () -> new ObjectMapper());
        context.registerBean(ReviewMapper.class, () -> reviews);
        context.registerBean(ReviewPublishTaskMapper.class, () -> tasks);
        context.registerBean(FollowMapper.class, () -> sessions.getMapper(FollowMapper.class));
        context.registerBean(NotificationSettingsMapper.class, () -> sessions.getMapper(NotificationSettingsMapper.class));
        context.registerBean(CommunityDiagnosticsMapper.class, () -> sessions.getMapper(CommunityDiagnosticsMapper.class));
        context.registerBean(NotificationStreamMapper.class, () -> sessions.getMapper(NotificationStreamMapper.class));
        context.registerBean(MessageOutboxMapper.class, () -> sessions.getMapper(MessageOutboxMapper.class));
        context.registerBean(ReviewPublishDispatchService.class, () -> new ReviewPublishDispatchService(tasks, context.getBean(MessageOutboxService.class), 2, 1));
        var movies = mock(IMovieService.class);
        var users = mock(IUserService.class);
        UpdateChainWrapper<Movie> movieUpdate = mock(UpdateChainWrapper.class);
        UpdateChainWrapper<User> userUpdate = mock(UpdateChainWrapper.class);
        when(movieUpdate.setSql(anyString())).thenReturn(movieUpdate);
        when(movieUpdate.eq(anyString(), any())).thenReturn(movieUpdate);
        when(userUpdate.setSql(anyString())).thenReturn(userUpdate);
        when(userUpdate.eq(anyString(), any())).thenReturn(userUpdate);
        when(movies.update()).thenReturn(movieUpdate);
        when(users.update()).thenReturn(userUpdate);
        when(movieUpdate.update()).thenAnswer(i -> jdbc.update("UPDATE movie SET rating_sum=rating_sum+8,rating_count=rating_count+1 WHERE id=1") == 1);
        when(userUpdate.update()).thenAnswer(i -> jdbc.update("UPDATE user SET review_count=review_count+1 WHERE id=1") == 1);
        when(movies.getById(any())).thenAnswer(i -> {
            Movie m = new Movie(); m.setId(((Number)i.getArgument(0)).longValue()); m.setStatus(1); return m;
        });
        when(movies.listByIds(anyCollection())).thenAnswer(i -> ((Collection<Long>)i.getArgument(0)).stream().map(id -> {
            Movie m = new Movie(); m.setId(id); m.setTitle("测试电影"); return m;
        }).toList());
        when(users.listByIds(anyCollection())).thenAnswer(i -> ((Collection<Long>)i.getArgument(0)).stream().map(id -> {
            User u = new User(); u.setId(id); u.setNickname("测试作者"); return u;
        }).toList());
        var likes = mock(ILikeRecordService.class);
        com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper<LikeRecord> likeQuery = mock(com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper.class);
        when(likes.query()).thenReturn(likeQuery);
        when(likeQuery.eq(anyString(), any())).thenReturn(likeQuery);
        when(likeQuery.in(anyString(), anySet())).thenReturn(likeQuery);
        when(likeQuery.list()).thenReturn(List.of());
        context.registerBean(IMovieService.class, () -> movies);
        context.registerBean(IUserService.class, () -> users);
        context.registerBean(ILikeRecordService.class, () -> likes);
        context.registerBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class));
        context.registerBean(ReviewCommentMapper.class, () -> mock(ReviewCommentMapper.class));
        context.registerBean(ElasticsearchOperations.class, () -> mock(ElasticsearchOperations.class));
        context.registerBean(ReviewSearchRepository.class, () -> mock(ReviewSearchRepository.class));
        var vip = mock(VipIdentityService.class);
        when(vip.activeUserIds(anyCollection())).thenReturn(Set.of());
        context.registerBean(VipIdentityService.class, () -> vip);
        context.registerBean(CacheAfterCommitService.class, () -> mock(CacheAfterCommitService.class));
        context.refresh();
        dispatch = context.getBean(ReviewPublishDispatchService.class);
        service = context.getBean(IReviewService.class);
    }

    private void script(String path) throws Exception {
        String sql = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8)
                .replaceAll("(?i)USE shineconnoisseur;", "");
        try (var connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8));
        }
    }

    @BeforeEach
    void resetData() {
        assertEquals("shine_message_it", jdbc.queryForObject("SELECT DATABASE()", String.class));
        for (String table : List.of("user_notification_setting", "review_publish_task", "message_outbox", "message", "user_follow", "review", "movie", "user")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("INSERT INTO user(id,status) VALUES(1,1),(2,1),(3,1),(4,0),(5,1),(6,1)");
        jdbc.update("INSERT INTO movie(id,status) VALUES(1,1),(2,0)");
        var user = new UserDTO(); user.setId(1L); UserHolder.setUser(user);
    }

    @AfterEach void clearUser() { UserHolder.removeUser(); }
    @AfterAll void close() { if (context != null) context.close(); }

    private void review(long id, long author, long movie, int status) {
        jdbc.update("INSERT INTO review(id,user_id,movie_id,rating,content,status,create_time) VALUES(?,?,?,?,?,?,?)",
                id, author, movie, 8, "测试影评", status, LocalDateTime.of(2026,12,7,12,0));
    }

    private void follow(long id, long fan, long author) {
        jdbc.update("INSERT INTO user_follow(id,user_id,follow_user_id) VALUES(?,?,?)", id, fan, author);
    }

    private long task(long reviewId, long author) {
        new TransactionTemplate(tx).executeWithoutResult(s -> dispatch.enqueue(reviewId, author));
        return jdbc.queryForObject("SELECT id FROM review_publish_task WHERE review_id=?", Long.class, reviewId);
    }

    private void due(long id) {
        jdbc.update("UPDATE review_publish_task SET next_attempt_at=NOW(6) WHERE id=?", id);
    }

    @Test
    void databaseFiltersAndCursorBoundariesFollowCurrentRelations() {
        follow(10, 1, 2); follow(20, 1, 3); follow(30, 1, 4);
        for (long id = 1; id <= 12; id++) {
            jdbc.update("INSERT INTO movie(id,status) VALUES(?,1)", id + 10);
            review(id, id % 2 == 0 ? 2 : 3, id + 10, 1);
        }
        review(20, 4, 1, 1); review(21, 5, 1, 1); review(22, 2, 1, 2); review(23, 3, 2, 1);
        var first = (ScrollResult<ReviewVO>)service.followingReviews(null).getData();
        assertEquals(List.of(12L,11L,10L,9L,8L,7L,6L,5L,4L,3L), first.getList().stream().map(ReviewVO::getId).toList());
        assertTrue(first.getHasMore());
        assertEquals("测试作者", first.getList().getFirst().getNickName());
        var second = (ScrollResult<ReviewVO>)service.followingReviews(first.getNextCursor()).getData();
        assertEquals(List.of(2L,1L), second.getList().stream().map(ReviewVO::getId).toList());
        assertFalse(second.getHasMore()); assertNull(second.getNextCursor());
        assertThrows(BusinessException.class, () -> service.followingReviews("invalid"));
        assertThrows(BusinessException.class, () -> service.followingReviews(SeekCursor.encode("community-following:v1:2", LocalDateTime.now(), 1)));
        assertThrows(BusinessException.class, () -> service.followingReviews(SeekCursor.encode("user-reviews:1", 0, 1)));
        jdbc.update("DELETE FROM user_follow WHERE follow_user_id=2");
        var afterUnfollow = (ScrollResult<ReviewVO>)service.followingReviews(null).getData();
        assertEquals(List.of(11L,9L,7L,5L,3L,1L), afterUnfollow.getList().stream().map(ReviewVO::getId).toList());
        jdbc.update("UPDATE review SET status=0 WHERE id=11");
        assertEquals(5, ((ScrollResult<?>)service.followingReviews(null).getData()).getList().size());
        jdbc.update("UPDATE review SET status=1 WHERE id=11");
        assertEquals(6, ((ScrollResult<?>)service.followingReviews(null).getData()).getList().size());
        jdbc.update("DELETE FROM user_follow");
        assertTrue(((ScrollResult<?>)service.followingReviews(null).getData()).getList().isEmpty());
    }

    @Test
    void batchesKeepFixedUpperBoundAndSkipUnfollowedOrDisabledFans() {
        review(1, 1, 1, 1);
        follow(10,2,1); follow(20,3,1); follow(30,4,1); follow(40,5,1); follow(50,6,1);
        long id = task(1,1);
        dispatch.processBatch(id);
        assertEquals(2, countOutbox());
        assertEquals(50, jdbc.queryForObject("SELECT upper_follow_id FROM review_publish_task WHERE id=?", Long.class,id));
        follow(60,1,1);
        jdbc.update("DELETE FROM user_follow WHERE id=40");
        due(id); dispatch.processBatch(id);
        assertEquals(3, countOutbox());
        assertEquals("DONE", jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,id));
        dispatch.processBatch(id); assertEquals(3, countOutbox());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM message_outbox WHERE JSON_EXTRACT(payload,'$.userId') IN (1,4,5)",Integer.class));
    }

    private int countOutbox() { return jdbc.queryForObject("SELECT COUNT(*) FROM message_outbox",Integer.class); }

    @Test
    void migrationAddsMissingRelationPageIndexesOnExistingDatabase() throws Exception {
        jdbc.execute("ALTER TABLE user_follow DROP INDEX idx_following_page, DROP INDEX idx_followers_page");
        script("db/migrate_community_v2.sql");
        script("db/migrate_community_v2.sql");
        for (var index : Map.of("idx_following_page", "user_id:A,create_time:D,id:D",
                "idx_followers_page", "follow_user_id:A,create_time:D,id:D").entrySet()) {
            assertEquals(index.getValue(), jdbc.queryForObject("""
                    SELECT GROUP_CONCAT(CONCAT(column_name, ':', collation) ORDER BY seq_in_index)
                    FROM information_schema.statistics WHERE table_schema=DATABASE()
                      AND table_name='user_follow' AND index_name=?
                    """, String.class, index.getKey()));
        }
    }

    @Test
    void boundedFanoutAtSeveralAudienceSizes() throws Exception {
        review(1,1,1,1);
        var report=new StringBuilder("隔离库首次分发批次容量对照；每批200人，不代表端到端吞吐承诺。\n");
        var writer=new ReviewPublishDispatchService(tasks,context.getBean(MessageOutboxService.class),200,1);
        for(int size:new int[]{1000,10000,50000}) {
            jdbc.update("DELETE FROM user_follow");
            jdbc.update("DELETE FROM review_publish_task");
            jdbc.update("DELETE FROM message_outbox");
            var users=new ArrayList<Object[]>();var follows=new ArrayList<Object[]>();
            for(int i=0;i<size;i++){users.add(new Object[]{1000+i});follows.add(new Object[]{1000+i,1});}
            new TransactionTemplate(tx).executeWithoutResult(s->{
                jdbc.batchUpdate("INSERT IGNORE INTO user(id,status) VALUES(?,1)",users);
                jdbc.batchUpdate("INSERT INTO user_follow(user_id,follow_user_id) VALUES(?,?)",follows);
            });
            long id=task(1,1);
            long start=System.nanoTime();
            new TransactionTemplate(tx).executeWithoutResult(s->writer.processBatch(id));
            long elapsed=System.nanoTime()-start;
            assertEquals(200,countOutbox());
            assertEquals("PENDING",jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,id));
            due(id);
            new TransactionTemplate(tx).executeWithoutResult(s->writer.processBatch(id));
            assertEquals(400,countOutbox());
            report.append("粉丝数=").append(size).append(" 首批事务毫秒=").append(elapsed/1_000_000.0)
                    .append(" 两批生成400条不同接收者通知\n");
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/community-fanout-capacity.txt"),report);
    }

    @Test
    void mutedRawPageAdvancesBeforeDeliveringFollowingEligiblePage() {
        review(1,1,1,1); follow(10,2,1); follow(20,3,1); follow(30,5,1);
        var settings=context.getBean(NotificationSettingsMapper.class);
        assertNull(settings.enabled(2));
        settings.save(2,false); settings.save(3,false);
        long id=task(1,1); dispatch.processBatch(id);
        assertEquals(0,countOutbox());
        assertEquals(20,jdbc.queryForObject("SELECT last_follow_id FROM review_publish_task WHERE id=?",Long.class,id));
        assertEquals("PENDING",jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,id));
        due(id); dispatch.processBatch(id);
        assertEquals(1,countOutbox());
        settings.save(2,true);
        due(id); dispatch.processBatch(id);
        assertEquals(1,countOutbox());
    }

    @Test
    void concurrentSettingsAndDiagnosticsRemainConsistent() throws Exception {
        var settings=context.getBean(NotificationSettingsMapper.class);
        try(var pool=Executors.newFixedThreadPool(4)) {
            var writes=new ArrayList<Callable<Void>>();
            for(int i=0;i<12;i++) writes.add(()->{settings.save(2,false);return null;});
            for(var future:pool.invokeAll(writes)) future.get(5,TimeUnit.SECONDS);
        }
        assertEquals(false,settings.enabled(2));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM user_notification_setting",Integer.class));
        review(1,1,1,1); long id=task(1,1);
        var diagnostics=context.getBean(CommunityDiagnosticsMapper.class);
        assertEquals(id,diagnostics.tasks("PENDING",0,21).getFirst().getId());
        assertNotNull(diagnostics.task(id).getCreatedAt());
        assertEquals(1L,((Number)diagnostics.summary().get("pendingTasks")).longValue());
        var state=context.getBean(NotificationStreamMapper.class).state(1);
        assertEquals(0L,((Number)state.get("lastMessageId")).longValue());
        assertEquals(0L,((Number)state.get("unreadCount")).longValue());
    }

    @Test
    void refollowAfterUpperBoundDoesNotReceiveOldTaskAndRedisIsNotRead() {
        clearInvocations(context.getBean(StringRedisTemplate.class));
        review(1,1,1,1); follow(10,2,1); follow(20,3,1); follow(30,5,1);
        long id = task(1,1);
        dispatch.processBatch(id);
        jdbc.update("DELETE FROM user_follow WHERE id=30");
        follow(40,5,1);
        due(id); dispatch.processBatch(id);
        assertEquals(2,countOutbox());
        verifyNoInteractions(context.getBean(StringRedisTemplate.class));
        assertEquals("DONE",jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,id));
    }

    @Test
    void concurrentRestoreOnlyOneStateTransitionWins() throws Exception {
        review(1,1,1,0);
        var stale = reviews.selectWithDeleted(1L,1L);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            Callable<Boolean> restore = () -> {
                start.await();
                return new TransactionTemplate(tx).execute(s -> reviews.restoreReview(stale));
            };
            var first = pool.submit(restore); var second = pool.submit(restore);
            start.countDown();
            assertNotEquals(first.get(5,TimeUnit.SECONDS),second.get(5,TimeUnit.SECONDS));
        }
        jdbc.update("UPDATE review SET status=2 WHERE id=1");
        assertFalse(reviews.restoreReview(stale));
        assertEquals(2,jdbc.queryForObject("SELECT status FROM review WHERE id=1",Integer.class));
    }

    @Test
    void failedCounterUpdateRollsBackActualPublication() {
        var users = context.getBean(IUserService.class);
        var userUpdates = users.update();
        doReturn(false).when(userUpdates).update();
        var dto = new ReviewDTO(); dto.setTitle("统计失败"); dto.setContent("测试内容"); dto.setRating(8); dto.setSpoiler(0);
        try {
            assertThrows(BusinessException.class, () -> service.publishReview(dto,1L));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM review",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT rating_count FROM movie WHERE id=1",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM review_publish_task",Integer.class));
        } finally {
            doAnswer(i -> jdbc.update("UPDATE user SET review_count=review_count+1 WHERE id=1") == 1).when(userUpdates).update();
        }
    }

    @Test
    void compareCandidateIndexesOnIsolatedData() throws Exception {
        var movies = new ArrayList<Object[]>();
        var rows = new ArrayList<Object[]>();
        var users = new ArrayList<Object[]>();
        var relations = new ArrayList<Object[]>();
        for (int i=1;i<=6000;i++) {
            movies.add(new Object[]{i+10});
            rows.add(new Object[]{i, i%100==0 ? 2 : 3, i+10});
            users.add(new Object[]{i+100});
            relations.add(new Object[]{i,i+100,i%3==0 ? 1 : 2});
        }
        new TransactionTemplate(tx).executeWithoutResult(s -> {
            jdbc.batchUpdate("INSERT INTO movie(id) VALUES(?)",movies);
            jdbc.batchUpdate("INSERT INTO review(id,user_id,movie_id,rating,content,create_time) VALUES(?,?,?,8,'索引测试', '2026-12-07 12:00:00')",rows);
            jdbc.batchUpdate("INSERT INTO user(id) VALUES(?)",users);
            jdbc.batchUpdate("INSERT INTO user_follow(id,user_id,follow_user_id) VALUES(?,?,?)",relations);
        });
        follow(7000,1,2);
        String feed="SELECT r.id FROM review r %s WHERE r.status=1 AND EXISTS (SELECT 1 FROM user_follow f WHERE f.user_id=1 AND f.follow_user_id=r.user_id) AND EXISTS (SELECT 1 FROM user u WHERE u.id=r.user_id AND u.status=1) AND EXISTS (SELECT 1 FROM movie m WHERE m.id=r.movie_id AND m.status=1) ORDER BY r.create_time DESC,r.id DESC LIMIT 11";
        String fans="SELECT f.id FROM user_follow f %s JOIN user u ON u.id=f.user_id AND u.status=1 WHERE f.follow_user_id=1 AND f.id>2000 AND f.id<=5000 ORDER BY f.id LIMIT 200";
        var report=new StringBuilder("社区隔离数据查询计划，影评与关系各 6000 条；耗时仅用于本地对照。\n");
        report.append("仅现有索引 关注稀疏作者\n").append(jdbc.queryForObject("EXPLAIN ANALYZE "+feed.formatted(""),String.class)).append('\n');
        follow(7001,1,3);
        report.append("仅现有索引 关注多数作者\n").append(jdbc.queryForObject("EXPLAIN ANALYZE "+feed.formatted(""),String.class)).append('\n');
        jdbc.update("DELETE FROM user_follow WHERE id=7001");
        jdbc.execute("ALTER TABLE review ADD INDEX idx_community_global_probe(status,create_time DESC,id DESC), ADD INDEX idx_community_author_probe(user_id,status,create_time DESC,id DESC)");
        jdbc.execute("ALTER TABLE user_follow ADD INDEX idx_community_follower_probe(follow_user_id,id)");
        try {
            for(String distribution:List.of("关注稀疏作者","关注多数作者")) {
                if(distribution.equals("关注多数作者")) follow(7001,1,3);
                var expected=jdbc.queryForList(feed.formatted(""),Long.class);
                for(String index:List.of("自动选择","idx_status_create_time","idx_review_user_seek","idx_community_global_probe","idx_community_author_probe")) {
                    String sql=feed.formatted(index.equals("自动选择") ? "" : "FORCE INDEX ("+index+")");
                    assertEquals(expected,jdbc.queryForList(sql,Long.class));
                    report.append(distribution).append(' ').append(index).append('\n')
                            .append(jdbc.queryForObject("EXPLAIN ANALYZE "+sql,String.class)).append('\n');
                }
            }
            var expected=jdbc.queryForList(fans.formatted(""),Long.class);
            for(String index:List.of("idx_followers_page","idx_community_follower_probe")) {
                String sql=fans.formatted("FORCE INDEX ("+index+")");
                assertEquals(expected,jdbc.queryForList(sql,Long.class));
                report.append("粉丝分批 ").append(index).append('\n')
                        .append(jdbc.queryForObject("EXPLAIN ANALYZE "+sql,String.class)).append('\n');
            }
            java.nio.file.Files.writeString(java.nio.file.Path.of("target/community-query-plans.txt"),report);
        } finally {
            jdbc.execute("ALTER TABLE review DROP INDEX idx_community_global_probe, DROP INDEX idx_community_author_probe");
            jdbc.execute("ALTER TABLE user_follow DROP INDEX idx_community_follower_probe");
        }
    }

    @Test
    void failedBatchRollsBackOutboxAndProgressThenRecovers() {
        review(1,1,1,1); follow(10,2,1); follow(20,3,1);
        long id = task(1,1);
        jdbc.execute("ALTER TABLE message_outbox ADD CONSTRAINT ck_community_fail_outbox CHECK (JSON_EXTRACT(payload,'$.userId') <> 3)");
        try {
            var failure = assertThrows(RuntimeException.class, () -> dispatch.processBatch(id));
            assertTrue(failure.getMessage().contains("ck_community_fail_outbox"));
            assertEquals(0, countOutbox());
            assertEquals(0, jdbc.queryForObject("SELECT last_follow_id FROM review_publish_task WHERE id=?",Long.class,id));
            assertNull(jdbc.queryForObject("SELECT upper_follow_id FROM review_publish_task WHERE id=?",Long.class,id));
            dispatch.retry(id,new IllegalStateException());
            assertEquals(1,jdbc.queryForObject("SELECT attempts FROM review_publish_task WHERE id=?",Integer.class,id));
        } finally { jdbc.execute("ALTER TABLE message_outbox DROP CHECK ck_community_fail_outbox"); }
        due(id); dispatch.processBatch(id);
        assertEquals(2,countOutbox());
        assertEquals("DONE",jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,id));
        dispatch.retry(id,new IllegalStateException());
        assertEquals(0,jdbc.queryForObject("SELECT attempts FROM review_publish_task WHERE id=?",Integer.class,id));
    }

    @Test
    void taskRowLockSkipsConcurrentProcessorAndResumeUsesCommittedProgress() throws Exception {
        review(1,1,1,1); follow(10,2,1); follow(20,3,1); follow(30,5,1);
        long id=task(1,1);
        var pool=Executors.newSingleThreadExecutor();
        try {
            new TransactionTemplate(tx).executeWithoutResult(s -> {
                assertNotNull(tasks.lockDue(id));
                try { pool.submit(() -> dispatch.processBatch(id)).get(5,TimeUnit.SECONDS); }
                catch(Exception e){throw new IllegalStateException(e);}
                assertEquals(0,countOutbox());
            });
            dispatch.processBatch(id);
            due(id);
            var another = context.getBean(ReviewPublishDispatchService.class);
            pool.submit(() -> another.processBatch(id)).get(5,TimeUnit.SECONDS);
            assertEquals(3,countOutbox());
        } finally { pool.shutdownNow(); }
    }

    @Test
    void emptyAudienceCompletesAndHiddenReviewCancelsPermanently() {
        review(1,1,1,1); long empty=task(1,1); dispatch.processBatch(empty);
        assertEquals("DONE",jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,empty));
        review(2,2,1,0); long hidden=task(2,2); dispatch.processBatch(hidden);
        jdbc.update("UPDATE review SET status=1 WHERE id=2");
        follow(10,3,2); dispatch.processBatch(hidden);
        assertEquals("CANCELLED",jdbc.queryForObject("SELECT status FROM review_publish_task WHERE id=?",String.class,hidden));
        assertEquals(0,countOutbox());
        assertThrows(org.springframework.transaction.IllegalTransactionStateException.class, () -> dispatch.enqueue(3,1));
    }

    @Test
    void actualPublishRollsBackReviewAndCountersWhenTaskInsertFails() {
        var dto=new ReviewDTO(); dto.setTitle("测试标题"); dto.setContent("测试内容"); dto.setRating(8); dto.setSpoiler(0);
        jdbc.execute("ALTER TABLE review_publish_task ADD CONSTRAINT ck_community_fail_task CHECK (review_id < 0)");
        try {
            var failure = assertThrows(RuntimeException.class, () -> service.publishReview(dto,1L));
            assertTrue(failure.getMessage().contains("ck_community_fail_task"), failure::toString);
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM review",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT review_count FROM user WHERE id=1",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT rating_count FROM movie WHERE id=1",Integer.class));
        } finally { jdbc.execute("ALTER TABLE review_publish_task DROP CHECK ck_community_fail_task"); }
        assertTrue(service.publishReview(dto,1L).getSuccess());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM review_publish_task",Integer.class));
        jdbc.update("UPDATE review SET status=0 WHERE user_id=1");
        assertTrue(service.publishReview(dto,1L).getSuccess());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM review_publish_task",Integer.class));
        assertEquals(0,countOutbox());
    }

    @Test
    void publishNotificationSurvivesBrokerFailureAndDuplicateConsumption() throws Exception {
        review(1,1,1,1); follow(10,2,1);
        dispatch.processBatch(task(1,1));
        var outboxMapper = context.getBean(MessageOutboxMapper.class);
        var unavailable = mock(ConfirmedMessagePublisher.class);
        doThrow(new IllegalStateException("模拟 Broker 不可用")).when(unavailable).publish(anyString(),any(),anyString());
        new com.lzh.task.MessageOutboxTask(outboxMapper,unavailable).dispatch();
        assertEquals("PENDING",jdbc.queryForObject("SELECT status FROM message_outbox",String.class));
        var nativeFactory = new com.rabbitmq.client.ConnectionFactory();
        nativeFactory.setHost("127.0.0.1"); nativeFactory.setPort(25672);
        nativeFactory.setUsername("message_it"); nativeFactory.setPassword("message_it_only");
        nativeFactory.setVirtualHost("/shine-message-it"); nativeFactory.setAutomaticRecoveryEnabled(false);
        var rabbit = new com.lzh.config.RabbitConfig();
        rabbit.boundedRabbitIo().customize(nativeFactory);
        var connections = new org.springframework.amqp.rabbit.connection.CachingConnectionFactory(nativeFactory);
        connections.setPublisherConfirmType(org.springframework.amqp.rabbit.connection.CachingConnectionFactory.ConfirmType.CORRELATED);
        connections.setPublisherReturns(true);
        try {
            var admin = new org.springframework.amqp.rabbit.core.RabbitAdmin(connections);
            var topology = new com.lzh.config.MessageMQConfig();
            admin.declareExchange(topology.messageExchange());
            admin.declareQueue(topology.messageQueue());
            admin.declareBinding(topology.messageBinding(topology.messageQueue(),topology.messageExchange()));
            admin.purgeQueue(com.lzh.utils.MQConstants.MESSAGE_QUEUE,false);
            var template = rabbit.rabbitTemplate(connections,rabbit.messageConverter(),
                    new org.springframework.boot.autoconfigure.amqp.RabbitTemplateConfigurer(new org.springframework.boot.autoconfigure.amqp.RabbitProperties()));
            var publisher = new com.lzh.service.impl.ConfirmedMessagePublisherImpl(template,connections);
            jdbc.update("UPDATE message_outbox SET next_attempt_at=NOW(6)");
            new com.lzh.task.MessageOutboxTask(outboxMapper,publisher).dispatch();
            assertEquals("SENT",jdbc.queryForObject("SELECT status FROM message_outbox",String.class));
            var raw = rabbit.deadLetterRabbitTemplate(connections).receive(com.lzh.utils.MQConstants.MESSAGE_QUEUE,5000);
            assertNotNull(raw);
            var messages = mock(IMessageService.class);
            when(messages.save(any())).thenAnswer(i -> {
                Message m=i.getArgument(0);
                return jdbc.update("INSERT INTO message(user_id,from_user_id,type,target_type,target_id,content,status) VALUES(?,?,?,?,?,?,?)",
                        m.getUserId(),m.getFromUserId(),m.getType(),m.getTargetType(),m.getTargetId(),m.getContent(),m.getStatus())==1;
            });
            var failures=mock(MessageFailureService.class);
            when(failures.decode(any())).thenAnswer(i -> new ObjectMapper().readValue((byte[])i.getArgument(0),com.lzh.dto.MessageDTO.class));
            var consumer=new com.lzh.consumer.MessageConsumer(messages,context.getBean(MessageOutboxService.class),failures);
            consumer.handleMessage(raw);
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE user_id=2 AND type=5 AND target_type=1 AND target_id=1",Integer.class));
            jdbc.update("UPDATE message SET status=1");
            consumer.handleMessage(raw);
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM message",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT status FROM message",Integer.class));
        } finally { connections.destroy(); }
    }
}
