# 深分页修复与验证

## 最终行为

- 随机跳页最多 100 页，每页 10 条。Java 统一在 `Pagination.current()` 拒绝超出窗口的请求；Python 查询服务也检查页码，最大 offset 为 990。负页码的 Java 兼容行为仍归一为第一页。
- Vue 页码控件限制可浏览总数为 1000，并显示范围提示。电影详情影评、旧版滚动接口和影评搜索到达上限后不再提示下一页。
- ES 的窗口超限异常不再走 MySQL 降级，避免窗口拒绝转成昂贵数据库查询；正常服务故障仍支持受限窗口内的降级。搜索采用有界页码，本次没有实现 ES PIT/search_after。
- 我的影评、用户影评、根评论、子回复、我的评论新增 `/scroll/...` 游标接口，Vue 已接入。SQL 使用排序字段与 ID 的复合边界，所有游标查询 offset=0、limit=11、关闭 COUNT。读取后返回最多 10 条及 nextCursor。
- 游标验证长度、业务范围、字段数量和数值/日期格式；值通过 SQL 参数绑定。用户与状态筛选始终独立存在，游标不授予额外访问权限。
- Agent 会话新增 `/sessions/scroll`，按 Redis 上一页末条排名继续读取，不重扫前页。游标绑定用户、末条 ID、分数；同分成员由 Redis 的成员顺序定位。末条被删除或移动时明确要求刷新，前端提供刷新按钮。单次最多检查 110 个索引成员，避免大量孤儿索引拖慢单次请求。
- 收藏、关注、粉丝关系数量超过 1000 时，不在缓存未命中请求中查询全量关系重建缓存；直接返回有界数据库页。较小关系集合继续沿用缓存重建。
- 增加 11 个 MySQL 索引，覆盖评论与个人影评游标、电影影评、影评增量同步、消息、收藏、关注和粉丝的查询路径。索引脚本可以重复运行。

## 验证结果

| 验证 | 最终结果 |
|---|---|
| Java 工具、服务、HTTP 路由回归 | 102 通过，0 失败/错误/跳过 |
| Agent 会话、查询、API、工具回归 | 88 通过 |
| Vue 实际脚本行为测试 | 11 通过 |
| Vite 生产构建 | 通过，仍有既有 CSS `:deep` 和包体积提示 |
| MySQL 8 隔离容器 | 索引迁移重复执行成功，11 个新增索引存在 |
| 10 万条合成评论 | OFFSET 与游标查询返回相同的 11 个 ID |

数据库测试使用新建的无网络临时 MySQL 容器，未挂载业务数据。测试结束后已删除容器。

### 真实执行计划对比

根评论按 `like_count DESC, create_time DESC, id DESC` 排序，查询靠后的相同结果集，使用 `idx_comment_root_seek`：

| 查询 | 索引实际读取条数 | 本次单次实际耗时 |
|---|---:|---:|
| `LIMIT 11 OFFSET 90000` | 90011 | 约 58.3 ms |
| 复合游标边界 + `LIMIT 11` | 11 | 约 0.141 ms |

两者返回 ID 均为 `10000,9999,...,9990`。此数据是隔离环境的一次 EXPLAIN ANALYZE 结果，用于验证访问方式；不是生产压测或性能 SLA。

### 回归命令

Java（backend/ShineConnoisseur）：

```text
mvn -Dtest=PaginationTest,SeekCursorTest,PaginationHttpTest,AdminPaginationTest,ReviewServiceImplTest,ReviewCommentServiceImplTest,MovieServiceImplTest,FollowServiceImplTest,MessageServiceImplTest test
```

Agent（agent）：

```text
.venv/Scripts/python.exe -m pytest tests/test_session_cursor.py tests/test_session_pagination.py tests/test_query_pagination.py tests/test_api.py tests/test_tools.py -q
```

前端（frontend）：

```text
node --test tests/pagination.test.mjs
npm run build
```

覆盖：边界页、超大页码在查询前拒绝、ES 窗口错误不降级、游标 SQL 参数与 offset=0、路由传参、范围错误和非法游标、同分会话、末条删除或移动、会话深页只读 11 个 Hash、孤儿索引清理预算、大关系集合不全量回源、前端 cursor 传递/重试/刷新。

## 部署与兼容性

1. 新数据库：`docker-compose.yml` 已挂载 `docker/mysql/03-pagination-indexes.sql`，初始化时自动执行。
2. 已有数据库：必须单独执行该 SQL；重启已有 MySQL 数据卷不会自动执行初始化脚本。脚本只增加索引，不删除业务数据。本次只在隔离测试库执行，没有对业务数据库应用迁移。
3. Java、Agent 与前端应一起更新。旧页码接口仍可用，但不能请求超过 100 页；新增前端加载更多使用 nextCursor。
4. 根评论/个人影评的点赞数、会话更新时间仍可变化，游标不提供跨请求快照一致性。会话失效游标提供刷新入口；需要严格固定快照的场景仍需单独设计。
5. 深页上限控制偏移成本，不代表任意 LIKE 查询或 COUNT 都只扫描 1000 条。复杂筛选、精确总数及实际数据规模仍需结合生产执行计划评估。
6. 保留原有工作区支付审计及 Agent 配置修改，未提交、发布或重启业务服务。
