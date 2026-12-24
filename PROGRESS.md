# PROGRESS.md

## 1. 当前状态
- 当前里程碑：M0 环境与骨架（已完成）→ 准备进入 M1 抢票基线
- 整体进度：10%（M0 已合并 `main` 并打 tag `m0-scaffold`）
- 项目当前能否运行：能。`docker compose -f deploy/docker-compose.yml up -d` 拉起 MySQL/Redis/RocketMQ；`app-api` 与 `app-worker` 健康检查均返回 `UP`。
- 最后更新：2026-12-24

## 2. 里程碑清单
对应 DESIGN.md 第 13 节。M0–M2 原属备考计划阶段 1，若未完成则在寒假前后集中补完，M3 以后的时间窗口不要动。

- [x] M0 环境与骨架
- [ ] M1 抢票基线
- [ ] M2 Lua 预扣
- [ ] M3 报名状态机
- [ ] M4 候补队列
- [ ] M5 释放事件与事件通道
- [ ] M6 幂等、确认、窗口分级
- [ ] M7 扫描兜底与管理接口
- [ ] M8 双进程、鉴权与联调
- [ ] M9 实验一：分阶段压测
- [ ] M10 实验二：候补幂等性验证
- [ ] M11 实验三：故障与兜底验证
- [ ] M12 收尾

## 3. 当前任务
- 任务：M1 抢票基线（尚未开工）——活动与报名基础接口（MySQL 条件更新版）、100 线程抢 10 名额并发测试、账目核对脚本、JMeter 基线脚本（无鉴权临时基线，正式对比在 M9 带鉴权重跑）。
- 涉及模块 / 文件：`enroll/`、`app-api/`、`jmeter/`、`docs/`
- 完成标志：100 线程抢 10 名额成功数恰为 10，无重复报名，四数/恒等式闭合；无鉴权临时基线数据入实验记录表。
- 当前卡点：无

## 4. 下一步
1. M1：在 `enroll/` 实现 `event` / `enrollment` 实体、Mapper、活动详情与创建/列表接口、MySQL 条件更新版报名接口（先 `INSERT enrollment`，捕获唯一键冲突后区分有效报名/重报，最后 `UPDATE event`）。
2. M1：编写 100 线程抢 10 名额的并发测试（线程池 + `CountDownLatch`）和账目核对断言。
3. M1：准备 JMeter 基线脚本，跑出无鉴权临时基线数据并记录到 `docs/`。

## 5. 已完成记录
- 2026-12-21：完成 AGENTS.md、DESIGN.md、PROGRESS.md 初稿（关键文件：三份文档；关键决策：见 DESIGN.md 第 10 节）
- 2026-12-24：M0 全部验收通过。`docker compose -f deploy/docker-compose.yml up -d` 成功拉起 MySQL 8.0（7 张表已自动初始化）、Redis 7.4（`PONG`）、RocketMQ 5.3.1 NameServer + Broker（`boot success`）；`app-api /health` 返回 `mysql: UP, redis: UP, status: UP`，`app-worker /health` 返回 `status: UP`。合并至 `main` 并打 tag `m0-scaffold`。

**更早的摘要**：无。

## 6. 遗留问题与技术债
| 问题 | 影响 | 计划处理时间 / 里程碑 |
|---|---|---|
| 暂无 | — | — |

## 7. 待我决策的问题
- 以下事项已于 2026-12-23 确认，依赖版本已于 2026-12-24 锁定（详见 DESIGN.md 第 4、14 节）：`groupId=com.slotflow`、`Spring Boot 3.3.13`、`MyBatis-Plus 3.5.9`、`Redisson 3.37.0`、`rocketmq-spring-boot-starter 2.3.1`、M0 暂不配代码检查工具、活动开始后停止递补、爽约仅运营标记触发、`PENDING_CHECKIN` 活动开始前 30 分钟迁移、`event.next_seq` 原子自增领号、扫描阈值 30 秒 / 间隔 15 秒。
- 可选后置：是否做异步落库对照实验 v3（约 3–4 天，主线 M0–M11 完成后再决定）。

## 8. 踩坑记录
- 2026-12-24：Docker Compose 启动 MySQL 时本机 `3306` 已被占用 → 查出是本机 `MySQL80` 服务默认 `Auto` 开机自启 → 改为 `Manual` 并停止，`3306` 留给容器（`docker-compose.yml` 也保留 `${MYSQL_PORT:-3306}` 备用）。
- 2026-12-24：首次直连 Docker Hub 拉镜像超时（`unexpected EOF`）→ 重拉时 `mysql:8.0` / `redis:7.4-alpine` 已缓存，仅补拉 `apache/rocketmq:5.3.1` 成功；若后续拉镜像慢可在 Docker Desktop 配国内镜像源。
- 2026-12-24：PowerShell 5.1 用 `docker exec ... sh -c 'mysql -e "SHOW TABLES;"'` 报 `ERROR 1064` → 引号被 PowerShell 剥离 → 改用管道 `'SHOW TABLES;' | docker exec -i ...` 或 `-it` 交互登录。

## 9. 重要变更记录
- 2026-12-21：初始版本，由《简历项目大纲》与《项目一开发计划》迁移为 AGENTS / DESIGN / PROGRESS 三份文档。
- 2026-12-23：`promote` 与超时处理从 `scheduler` 移到 `waitlist`，`scheduler` 只做触发且仅 Worker 依赖（否则 API 进程会启动消费者）；`CurrentUser` 接口移到 `common`；本地已满标记改为只靠短过期失效（跨进程清不到）；补充候补重新排队规则。
- 2026-12-23：项目定名 slotflow（仓库名、目录与包名用小写，标题与简历写 SlotFlow）。
- 2026-12-23：确认开工前决策（`groupId=com.slotflow`、Boot `3.3.x`/`3.4.x`、暂不配格式化工具等），并修正三份文档中重报冲突处理、Redis `afterCommit` 时机、四数闭合与恒等式分阶段口径、M1/M2 无鉴权临时基线标注、RocketMQ 5.x 不启 Proxy 及端口/堆内存配置、`release` 仅放 Producer。
- 2026-12-24：M0 完成并打 tag `m0-scaffold`；锁定全部核心依赖版本，`sql/init.sql` 已一次建全 7 张表。
