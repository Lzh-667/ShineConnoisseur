# 索引优化与升级说明

本轮落实已确认的优先项，不改业务查询的排序或分页语义。要求 MySQL 8.0。

## 本轮调整

| 表 | 调整 | 用途 |
| --- | --- | --- |
| review | 唯一键改为 `(user_id,movie_id)` | 与删除后恢复原影评、封禁后禁止重发的逻辑一致 |
| payment_order | 新增 `idx_order_status_update(status,update_time,id)` | 对账任务按状态筛选及更新时间范围扫描 |
| payment_order | 新增 `idx_order_user_paid(user_id,pay_time DESC,id DESC)` | 用户最近支付订单及退款锁定读取 |
| movie | 用 `idx_movie_hot(status,rating_count DESC,rating_sum DESC,release_date DESC)` 替换 `idx_status_rating` | 热门电影候选排序 |
| 各分页表 | 单表建库脚本补齐已有的 11 个分页/同步索引 | 与 Docker 分页迁移一致 |

删除以下 9 个用途被保留索引覆盖的单列索引：

- `like_record.idx_user`
- `movie_favorite.idx_user_id`
- `message.idx_user_id`
- `review.idx_user_id`、`review.idx_movie_id`
- `review_comment.idx_review_id`、`review_comment.idx_root_id`、`review_comment.idx_user_id`
- `user_follow.idx_follow_user_id`

保留支付表用户单列索引，以支持 `user_id=? ORDER BY id DESC LIMIT 20`；保留过期扫描、商品外键与支付幂等唯一键。保留消息未读统计索引与两种分页索引。

Agent ORM 补齐 SQL 已有的 `idx_profile_updated`、`idx_event_user_time` 声明。`create_all` 不会给已存在的表补索引；既有 Agent 表需根据实际结构另行迁移，本轮不强制创建或删除其索引。

## 权威入口

- 新 Docker 数据卷：`docker/mysql/init.sql` 包含最终业务索引；Compose 继续执行退款、分页脚本，再挂载本轮迁移为 `04-index-optimization.sql`。
- 已有业务数据库：执行 `backend/ShineConnoisseur/src/main/resources/db/migrate_index_optimization.sql`，不要求先运行分页迁移。
- 后端单表建库：本轮涉及的 `create_*.sql` 已与 Docker 最终索引对齐。
- `docker/mysql/dump_raw.sql` 是被 Git 忽略的历史导出，不作为建库入口；本迁移兼容其中影评唯一键的旧名称 `idx_user_movie`。

迁移要求业务表及当前支付字段已经建立，不负责从任意旧版升级全部字段。脚本固定使用 `shineconnoisseur`，自定义数据库名需要先调整副本。已有数据卷不会因为重启容器而自动执行迁移。

## 已有库执行步骤

1. 备份数据库，在维护窗口暂停应用写入及支付、消息定时任务。
2. 先运行以下只读检查：

```sql
SELECT user_id, movie_id, COUNT(*) AS row_count,
       GROUP_CONCAT(id ORDER BY id) AS review_ids
FROM shineconnoisseur.review
GROUP BY user_id, movie_id
HAVING COUNT(*) > 1;
```

3. 如有重复，人工核对记录及关联评论、点赞和评分统计后处理。迁移不会自动删除或合并影评。
4. 使用有 ALTER、INDEX、CREATE ROUTINE、ALTER ROUTINE、EXECUTE 和读取权限的迁移账号，以 UTF-8 打开并执行完整迁移文件。客户端需支持 `DELIMITER`；不得启用遇错继续或 `--force`。
5. 检查最终索引，使用实际数据运行关键查询的 `EXPLAIN ANALYZE`，确认后恢复业务。

脚本先检查重复影评，再用同一条 ALTER 原子替换唯一约束。随后建立所有替代索引，最后删除旧索引。同名索引会校验列顺序、升降序、前缀长度与唯一性；不一致则报错，不静默覆盖。

DDL 会隐式提交，不能依赖事务整体回滚。除最初重复数据检查之外，后续错误可能发生在部分 DDL 已完成之后；修复原因后可重跑。失败时可能保留 `sc_index_*_v4` 辅助存储过程，重跑时重建，成功后清理。不要并发运行本迁移。

## 验证与性能边界

```powershell
python test/index_optimization_mysql.py
```

Docker 不在 PATH 时可用 `--docker` 指定可执行文件。测试使用随机命名的临时 MySQL 8.0 容器、内存数据目录，不发布主机端口、不挂载业务数据卷；结束后只清理该容器。

测试覆盖新建库、旧库有/无分页索引、重复执行、数据保留、跨状态唯一约束、影评恢复、旧唯一键名称、错误索引定义中止、单表入口一致性，以及合成数据上的默认查询计划与强制索引访问能力。强制索引仅用于验证能力，不改变业务 SQL，也不是生产性能收益证明。

2026-11-01 验证结果：上述 MySQL 集成检查全部通过，Agent ORM 索引元数据检查通过。每表 4,000 条合成数据下，支付对账和最近支付查询主动选择新增索引；热门电影查询默认选择全表扫描，强制索引验证可消除排序。此结果仅说明访问能力，不代表实际业务负载的加速比例。测试结束后临时容器已清理，未对已有业务数据库执行迁移。

多状态对账查询仍可能需要全局排序；新索引主要缩小候选扫描。最近关闭订单按 ID 游标扫描仍存在时间过滤与 ID 顺序的取舍。热门电影索引不完整匹配 VIP 推荐的 `rating_count,id` 排序，本轮未另加推荐索引。

后台列表、年度退款统计、Agent 最近行为、模糊搜索替代方案，以及其他没有明确用途的索引删除，仍需依据实际负载决定。
