# PROGRESS.md

## 1. 当前状态
- 当前里程碑：M0 环境与骨架（代码骨架与单测已完成，待 Docker Desktop 启动后验证 Compose 与 `/health` 实时连通）
- 整体进度：5%（M0 代码骨架已就绪）
- 项目当前能否运行：`mvn clean install` 与单元测试已通过；依赖容器待 Docker Desktop 启动后用 `docker compose` 拉起。
- 最后更新：2026-12-24

## 2. 里程碑清单
对应 DESIGN.md 第 13 节。M0–M2 原属备考计划阶段 1，若未完成则在寒假前后集中补完，M3 以后的时间窗口不要动。

- [ ] M0 环境与骨架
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
- 任务：M0 环境与骨架——用 Docker Compose 拉起 MySQL、Redis、RocketMQ（NameServer + Broker），创建 Maven 多模块工程，建表脚本，统一返回体与全局异常，`CurrentUser` 抽象（dev 实现读 `X-Student-Id`），健康检查接口。
- 涉及模块 / 文件：`pom.xml`、`common/`、`app-api/`、`app-worker/`、`deploy/docker-compose.yml`、`deploy/.env.example`、`sql/`
- 完成标志：`docker compose -f deploy/docker-compose.yml up -d` 一条命令拉起全部依赖；`app-api` 启动后连通 MySQL 与 Redis；健康检查返回正常；RocketMQ 内存已调小；构建与测试命令能在 PowerShell 里复制运行。
- 当前卡点：等待 Docker Desktop 引擎启动；本机 PID 9920 已占用 `3306` 端口（启动 Compose 前需停掉本机 MySQL 或在 `deploy/.env` 中设 `MYSQL_PORT=3307`）。

## 4. 下一步
1. M0：按已确认的 `com.slotflow`、Spring Boot `3.3.x`（或 `3.4.x`）锁定与 MyBatis-Plus、Redisson、RocketMQ starter 的兼容补丁版本，生成多模块骨架（`common`、`state`、`auth`、`enroll`、`waitlist`、`release`、`scheduler`、`admin`、`app-api`、`app-worker`）。
2. M0：写 `deploy/docker-compose.yml`（MySQL 8.0、Redis 7.x、RocketMQ 5.x），调小 RocketMQ 堆内存，`.env.example` 给出所需变量。
3. M1：建 `event`、`student`、`enrollment` 表与活动、报名基础接口（MySQL 条件更新版），并编写 100 线程抢 10 名额的并发测试和 JMeter 基线脚本。

## 5. 已完成记录
- 2026-12-21：完成 AGENTS.md、DESIGN.md、PROGRESS.md 初稿（关键文件：三份文档；关键决策：见 DESIGN.md 第 10 节）
- 2026-12-24：完成 M0 代码骨架（10 个 Maven 模块、`common` 基础能力、`app-api`/`app-worker` 启动模块与健康检查、`deploy/docker-compose.yml`、`sql/init.sql`、`docs/dev-log.md`）。`mvn clean install` 全部 11 个工程 `BUILD SUCCESS`；单测通过 `ResultAndExceptionTest`（5/5）和 `HealthControllerTest`（2/2）。

**更早的摘要**：无。

## 6. 遗留问题与技术债
| 问题 | 影响 | 计划处理时间 / 里程碑 |
|---|---|---|
| 暂无 | — | — |

## 7. 待我决策的问题
- 以下事项已于 2026-12-23 确认（详见 DESIGN.md 第 14 节）：`groupId=com.slotflow`、Spring Boot `3.3.x`/`3.4.x`（具体补丁号 M0 核对锁定）、M0 暂不配代码检查工具、活动开始后停止递补、爽约仅运营标记触发、`PENDING_CHECKIN` 活动开始前 30 分钟迁移、`event.next_seq` 原子自增领号、扫描阈值 30 秒 / 间隔 15 秒。
- 可选后置：是否做异步落库对照实验 v3（约 3–4 天，主线 M0–M11 完成后再决定）。

## 8. 踩坑记录
- 暂无。（踩坑后按"日期：现象 → 原因 → 解决办法"追加，重要的同步追加到 AGENTS.md 第 8 节）

## 9. 重要变更记录
- 2026-12-21：初始版本，由《简历项目大纲》与《项目一开发计划》迁移为 AGENTS / DESIGN / PROGRESS 三份文档。
- 2026-12-23：`promote` 与超时处理从 `scheduler` 移到 `waitlist`，`scheduler` 只做触发且仅 Worker 依赖（否则 API 进程会启动消费者）；`CurrentUser` 接口移到 `common`；本地已满标记改为只靠短过期失效（跨进程清不到）；补充候补重新排队规则。
- 2026-12-23：项目定名 slotflow（仓库名、目录与包名用小写，标题与简历写 SlotFlow）。
- 2026-12-23：确认开工前决策（`groupId=com.slotflow`、Boot `3.3.x`/`3.4.x`、暂不配格式化工具等），并修正三份文档中重报冲突处理、Redis `afterCommit` 时机、四数闭合与恒等式分阶段口径、M1/M2 无鉴权临时基线标注、RocketMQ 5.x 不启 Proxy 及端口/堆内存配置、`release` 仅放 Producer。
