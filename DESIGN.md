# DESIGN.md

## 1. 项目背景与目标
- 背景：学生会、社团的热门活动（讲座、志愿服务、球赛门票等）在报名开放瞬间，常有几百人同时点击，名额只有几十个。问题有两层：
  - 开放瞬间的并发抢票：超员、重复报名、数据库被大量注定失败的请求打满。
  - 满员之后名额会"回流"：取消、爽约释放名额，需按候补顺序递补，递补后还要等学生在确认窗口内确认，超时再递补下一位。这条循环会遇到释放事件丢失或重复投递、扫描与消费并发、确认窗口并发等问题。
  - 与普通秒杀的区别：秒杀抢完即结束；本项目名额反复流转，难点从"抢得快"转向"流转得准"。
- 目标用户：学生（抢票、候补、确认、签到）；学生会运营人员（通过项目二、项目三调用本项目的管理接口）。
- 核心目标：
  1. 500 并发下零超员、零重复报名，并能用数据证明（名额总数、报名记录数、DB 剩余、Redis 剩余四个数闭合）。
  2. 候补递补在消息重投、双通道并发、多 Worker 并发下仍只发生一次。
  3. 每一层优化都能用压测数据解释"为什么有效"。
- 成功标准：实验一、二、三全部完成且数据入表；`docker compose up` 一键启动全部依赖与两个应用进程；管理接口契约稳定，项目二、三可直接对接；README 完整；简历中【X】全部替换。
- 项目性质与约束：简历项目，单人开发；时间窗口为备考计划的阶段 1、3、4（M0–M2 原属阶段 1，未完成则顺延至寒假前后）；本机 Windows + Docker Compose 环境；必须使用 Redis Lua、RocketMQ。

## 2. 范围与非目标
**要做（必须）**：
- 抢票主链路：Redis Lua 预扣 + MySQL 条件更新兜底 + 唯一约束
- 报名记录状态机、取消后重报（同一行迁移 + 历史表）
- 候补队列、递补通知（仅状态变化）、确认（条件更新）、确认窗口分级
- 释放事件表 + RocketMQ 事件通道 + 定时扫描兜底通道
- 递补幂等（认领释放事件）、"待分配"按活动串行调度
- 精简版登录鉴权（学号 + 密码、Redis token、双拦截器）
- 管理接口（只读 + 带幂等键的写接口）
- API 与 Worker 两进程，Docker Compose 一键部署
- 三组实验：分阶段压测、候补幂等性验证、故障与兜底验证

**可以做（时间允许）**：
- Prometheus + Grafana 指标
- 压测 v2 中的入口限流与黑名单拦截（本地"已满"标记成本低，尽量保留）
- 登录增强：失败次数限制、绝对过期上限
- 异步落库对照实验 v3（仅用于面试对比，见第 14 节）

**明确不做**：
- SpringCloud 微服务拆分（无独立扩容需求，只拆 API 与 Worker 两个进程）
- 真实短信 / 站内信推送
- 同一时间段活动互斥（"一人一活动"只指同一活动每人只能报一次）
- 短信验证码、第三方登录、复杂权限体系
- 学生侧前端（压测与演示用 JMeter 和 HTTP 脚本；审批与对账界面在项目三）
- 分库分表、名额分桶（仅作为面试扩展话题）

## 3. 用户与使用场景
| 角色 | 想做什么 | 关键场景 |
|---|---|---|
| 学生 | 抢到名额；抢不到时排候补；被递补后确认 | 报名开放瞬间点击报名；满员后加入候补；收到递补后在窗口内确认 |
| 学生 | 取消或签到 | 临时无法参加时取消，让名额流转；活动当天签到 |
| 运营人员（经项目二、三） | 处置异常、对账 | 释放名额、批量取消、标记爽约；发现"已释放未递补"后手动递补 |
| Worker（系统） | 保证名额正确流转 | 消费释放事件并递补；定时扫描兜底；处理确认超时 |

## 4. 技术栈
| 类别 | 选型 | 版本 |
|---|---|---|
| 语言 / 运行时 | Java | 17 |
| 主框架 | Spring Boot、MyBatis-Plus | Spring Boot `3.3.13`、`mybatis-plus-spring-boot3-starter 3.5.9`、`rocketmq-spring-boot-starter 2.3.1`（M0 已锁定） |
| 数据库 | MySQL | 8.0 |
| 缓存 / 锁 | Redis（Lua）、Redisson | `redis:7.4-alpine`、`redisson-spring-boot-starter 3.37.0` |
| 消息队列 | RocketMQ（NameServer + Broker） | `apache/rocketmq:5.3.1` |
| 鉴权 | BCrypt、Redis token、双拦截器 | 随 Spring Security Crypto / 项目依赖 |
| 构建 / 包管理 | Maven 多模块 | 3.9.x |
| 测试 | JUnit 5；Testcontainers（可选）；JMeter | JMeter 5.6.x |
| 部署 / 容器 | Docker Desktop（WSL2）、Docker Compose | 最新稳定版 |

## 5. 总体架构
```
 学生 / JMeter
      │  HTTP + token
      ▼
 ┌─────────────── app-api ────────────────┐
 │ 双拦截器 → 限流/本地已满标记 → Controller │
 │      → Service ──► Redis (Lua 预扣)      │
 │                └─► MySQL (事务)          │
 │   取消/爽约事务内写 release_event         │
 └───────────┬────────────────────────────┘
             │ 事务提交后发布 MQ
             ▼
        RocketMQ ───────► ┌──────── app-worker ────────┐
 MySQL(release_event) ───►│ 消费者 + 定时扫描(Redisson锁) │
                          │ → 触发 promote(行锁+认领)    │
                          └─────────────────────────────┘
 项目二 / 项目三 ──(服务间令牌)──► admin 管理接口
```
- 架构风格：分层单体（Maven 多模块），部署为 API 与 Worker 两个进程（两个启动模块 `app-api`、`app-worker` 分别组装业务模块，profile 只区分环境）。
- 通信方式：学生请求同步；释放事件走"事件表 + MQ（事件通道）+ 定时扫描（兜底通道）"，两条通道共用同一幂等逻辑。
- 关键思路：绝大多数请求注定失败，所以让它们在最前面被最便宜地挡掉（限流 → 本地已满标记 → Redis Lua），真正落到数据库的写请求数量级约等于名额数；正确性最终由 MySQL 条件更新与唯一约束保证。

## 6. 模块划分
| 模块 | 职责 | 依赖 |
|---|---|---|
| common | 统一返回体、全局异常、错误码、ID 生成、RedisKeys、幂等工具、`CurrentUser` 接口 | 无 |
| state | 报名记录与候补记录的状态机，条件更新的唯一入口 | common |
| auth | 学号密码登录、token、双拦截器、UserHolder（实现 `CurrentUser`）、登出 | common、Redis |
| enroll | 活动预热、Lua 抢票、DB 落库、取消、签到 | state、release、common、Redis、MySQL |
| waitlist | 加入候补、队列、确认、递补 `promote`、确认超时过期处理 | state、release、common、MySQL、Redis |
| release | 释放事件表、事件发布（仅 Producer，不放 Consumer） | state、common、MySQL、RocketMQ |
| scheduler | 只负责触发：MQ 消费者、定时扫描、Redisson 锁，调用 waitlist 与 state | waitlist、release、state、common、Redisson |
| admin | 管理接口（只读、带幂等键的写接口、对账异常） | enroll、waitlist、release、state |
| app-api | API 进程启动模块 | auth、enroll、waitlist、admin |
| app-worker | Worker 进程启动模块，组件扫描排除业务 controller | scheduler |

- 依赖规则：`app-*` → 业务模块 → `state` / `common`；业务模块之间不得循环依赖；所有状态变更只经 `state`；Worker 不装配 Web 鉴权；项目二、三只通过 admin 接口访问本项目，禁止直连本项目数据库。
- `scheduler` 只允许被 `app-worker` 依赖，任何业务模块（包括 admin）不得依赖它。

## 7. 数据模型
**实体关系**：`event` 1—N `enrollment`、1—N `waitlist`、1—N `release_event`；`student` 1—N `enrollment` / `waitlist`；`enrollment` 1—N `enrollment_history`。

**表设计**：
- `event`(id, title, total_slots, remaining, pending_slots, next_seq, open_time, start_time, status)
  - `remaining` 为可抢名额，`pending_slots` 为待分配名额，`next_seq` 为候补序号领取（事务内 `UPDATE event SET next_seq = next_seq + 1 WHERE id = ?` 原子自增后取旧值）
  - 状态：DRAFT / OPEN / CLOSED
- `student`(id, student_no, name, password_hash, role)
  - 唯一约束：`student_no`；role：STUDENT / ADMIN
- `enrollment`(id, event_id, student_id, status, retry_count, version, created_at, updated_at)
  - 唯一约束：`(event_id, student_id)`（防重复报名；取消后重报复用同一行）
  - 状态：ENROLLED / PENDING_CHECKIN / CHECKED_IN / NO_SHOW / CANCELLED
- `enrollment_history`(id, enrollment_id, from_status, to_status, reason, created_at)
  - 索引：`enrollment_id`
- `waitlist`(id, event_id, student_id, seq, status, notified_at, deadline, created_at)
  - 唯一约束：`(event_id, student_id)`、`(event_id, seq)`；索引：`(event_id, status, seq)`
  - 状态：WAITING / NOTIFIED / CONFIRMED / EXPIRED / CANCELLED
- `release_event`(id, event_id, source, status, created_at, processed_at)：**一条记录只代表一个名额**，批量释放 N 个写 N 条
  - source：CANCEL / NO_SHOW / EXPIRED；status：PENDING / PROCESSED；索引：`(status, created_at)`
- `admin_idempotency`(id, idem_key, response_snapshot, created_at)
  - 唯一约束：`idem_key`

**名额账目恒等式**（任何时刻都必须成立，是对账与全部并发测试的断言依据；M1–M2 无取消、无候补阶段可简化为“四数闭合”：`total_slots = 报名记录数 + DB remaining` 且 `DB remaining = Redis stock`，M3 及以后统一以本恒等式为准）：
```
total_slots = 有效报名数(ENROLLED + PENDING_CHECKIN + CHECKED_IN)
            + NOTIFIED 状态的候补数
            + pending_slots
            + remaining
```

**缓存 / 其他存储结构**：
- `event:{id}:stock`：String，可抢名额，活动预热时写入，不过期
- `event:{id}:users`：Set，已占名额的学生，不过期（取消时移除）
- `blacklist`：Set，黑名单
- `login:token:{token}`：Hash（学生 ID、姓名、角色），30 分钟滑动过期，剩余有效期低于一半才续期
- `login:fail:{studentNo}`：String，登录失败次数（可选）
- 应用内存：本地"已满"标记（每个进程各自的内存，靠短过期时间（如 1 秒，可配置）自动失效；递补在 Worker 进程里执行，清不到 API 进程的内存）

**状态流转**：
```
报名：ENROLLED → PENDING_CHECKIN → CHECKED_IN / NO_SHOW
      ENROLLED / PENDING_CHECKIN → CANCELLED → ENROLLED（重报，同一行，retry_count+1）
候补：WAITING → NOTIFIED → CONFIRMED / EXPIRED
      WAITING / NOTIFIED → CANCELLED
      EXPIRED / CANCELLED / CONFIRMED(报名已取消) → WAITING（重新排队，同一行，新 seq）
```
`PENDING_CHECKIN` 的迁移由 Worker 定时任务在活动开始前 30 分钟（可配置）统一触发。所有流转写成 `WHERE status = 原状态` 的条件更新。

## 8. 接口契约
- 统一返回格式：`{ "code": 0, "msg": "ok", "data": {}, "requestId": "..." }`
- 认证方式：学生接口 `Authorization: Bearer <token>`；管理接口 `X-Service-Token: <服务间令牌>`，与学生 token 分开校验；管理写接口必须带 `Idempotency-Key`。
- 身份约定：学生接口一律不接收 `student_id`；活动列表与详情可匿名访问（带 token 访问同样续期）。
- 错误码：

| 错误码 | 含义 |
|---|---|
| 0 | 成功 |
| 40001 | 参数错误 |
| 40101 | 未登录或 token 已过期 |
| 40301 | 无权限 |
| 42901 | 被限流 |
| 1001 | 名额已满 |
| 1002 | 已报名（幂等返回） |
| 1003 | 黑名单 |
| 1004 | 非法状态流转 |
| 1005 | 不可加入候补（名额未满或已占名额） |
| 1006 | 确认窗口已过 |
| 1007 | 前置条件已失效（管理写接口） |
| 1008 | 活动未开放或已结束 |

- 接口清单：

| 方法 | 路径 | 说明 | 入参 | 出参 |
|---|---|---|---|---|
| POST | /auth/login | 登录（匿名） | studentNo, password | token |
| POST | /auth/logout | 登出 | — | — |
| GET | /events, /events/{id} | 活动列表与详情（可匿名） | 分页 | 活动信息 |
| POST | /events/{id}/enroll | 报名（Lua + DB） | — | 报名结果 |
| POST | /events/{id}/cancel | 取消报名 | — | — |
| POST | /events/{id}/waitlist | 加入候补 | — | 位次 |
| POST | /waitlist/{id}/confirm | 确认递补 | — | 报名结果 |
| POST | /events/{id}/checkin | 签到 | — | — |
| GET | /events/{id}/my-status | 我的报名与候补状态 | — | 状态、位次 |
| GET | /admin/enrollments | 查报名记录（只读） | eventId, studentId?, 分页 | 列表 |
| GET | /admin/waitlist | 查候补队列（只读） | eventId, 分页 | 列表 |
| GET | /admin/checkins | 查签到日志（只读） | eventId, studentId? | 列表 |
| GET | /admin/reconcile/anomalies | 对账异常（只读） | eventId? | 两类异常条目 |
| POST | /admin/release | 释放名额（写） | eventId, studentId, reason | 结果 |
| POST | /admin/cancel-batch | 批量取消（写） | eventId, studentIds, reason | 逐项结果 |
| POST | /admin/mark-noshow | 标记爽约（写） | eventId, studentId, reason | 结果 |
| POST | /admin/promote | 手动递补（写，与自动递补认领同一释放事件） | releaseEventId | 结果 |

管理写接口约定：执行前重新校验前置状态，不满足返回 1007；同一 `Idempotency-Key` 重复调用返回第一次的结果。对账异常两类：已释放但候补未递补（条目带 `releaseEventId`）、确认超时未触发（先按超时处理生成释放事件，再走同一个 `promote`）。

## 9. 核心业务流程
**主链路 A：开放瞬间抢票**
1. 拦截器解析 token 得到学生身份（未登录返回 40101）。
2. 入口限流与本地"已满"标记，命中则直接返回。
3. Redis Lua 一步完成：黑名单判断 → 是否已占名额 → 库存是否大于 0 → 预扣并记录用户；返回码区分成功 / 已满 / 已报名 / 黑名单。
4. Lua 通过后开启 MySQL 事务：先 `INSERT enrollment`（唯一约束兜底）；若捕获唯一约束冲突，查该 `(event_id, student_id)` 行当前状态——有效报名（`ENROLLED`/`PENDING_CHECKIN`/`CHECKED_IN`）按幂等返回 `1002` 并回补 Redis，`CANCELLED` 则经 `StateService` 条件更新为 `ENROLLED`（`retry_count + 1`；影响 0 行按 `1002` 处理并回补）；**最后**执行 `UPDATE event SET remaining = remaining - 1 WHERE id = ? AND remaining > 0`，影响行数为 0 则回滚。
5. 提交成功返回；失败回补 Redis（从用户集合移除、库存加回）。

**主链路 B：取消与释放**
1. 同一数据库事务内：状态机条件更新（ENROLLED / PENDING_CHECKIN → CANCELLED）并写历史、`pending_slots + 1`、写 `release_event(PENDING)`。
2. 事务提交后（`afterCommit`）：从 Redis `users` 集合移除该学生，并发布 MQ 消息（携带 `release_event.id`）；失败只记 ERROR 日志，不影响业务，分别由对账/重新预热与扫描任务兜底。

**主链路 C：递补与确认**
1. 消费者或扫描任务调用 `promote(releaseEventId)`。
2. 事务内 `SELECT ... FOR UPDATE` 锁 `event` 行（同一活动串行）。
3. 认领释放事件：`UPDATE release_event SET status='PROCESSED' WHERE id=? AND status='PENDING'`，影响 0 行说明已处理过，直接返回。认领成功且有候补：条件更新候补 `WAITING → NOTIFIED` 并按分级窗口写 `deadline`，`pending_slots - 1`。无候补：`pending_slots - 1`、`remaining + 1`，提交后 Redis 库存加一（API 进程的本地已满标记靠短过期自动失效）。
4. 认领与递补在同一事务内，任一步失败一起回滚，由扫描任务重做；事务内不做任何远程调用。
5. 确认：`UPDATE waitlist SET status='CONFIRMED' WHERE id=? AND status='NOTIFIED' AND deadline > NOW()`，成功后同事务生成或迁移报名记录；总账目不变。事务提交后（`afterCommit`）把学生加入 Redis `users`（失败只记 ERROR 日志，由对账修复）。
6. 超时扫描：`NOTIFIED` 且 `deadline` 已过 → 条件更新为 EXPIRED，`pending_slots + 1` 并写 `release_event(source=EXPIRED)`，触发下一位递补。

**确认窗口分级**（`deadline` 在递补时刻计算并写入，窗口长度做成配置项）：

| 距活动开始 | 确认窗口 |
|---|---|
| 大于 24 小时 | 2 小时（默认） |
| 2 到 24 小时 | 1 小时 |
| 小于 2 小时 | 15 分钟 |

**异常分支（必须实现并测试）**：
- 重复请求：Lua 命中已占名额返回已报名；DB 唯一约束冲突时区分当前行状态——有效报名转为已报名（1002）幂等返回并回补 Redis，`CANCELLED` 则走重报条件更新。
- DB 失败：立即回补 Redis；进程在两步之间崩溃造成的"少卖"由对账与重新预热修复。
- MQ 消息丢失：扫描任务补处理未处理的 `release_event`。
- MQ 重复投递 / 双通道并发 / 多 Worker：释放事件认领 + `event` 行锁 + 扫描 Redisson 锁共同保证只递补一次。
- 确认与超时同时发生：同一状态字段上的条件更新，谁先成功谁生效。
- Worker 宕机：未处理事件重启后被扫描重放，无重复、无遗漏。
- Redis 重启或数据丢失：以 MySQL 为准重新预热库存与已占名额集合；对账任务发现偏差给出报告并可修复。
- 活动开始后的递补与名额处理：停止递补，名额不再回流（保留释放事件记录）。

## 10. 关键技术决策及理由
| 决策 | 理由 | 备选方案及放弃原因 |
|---|---|---|
| Redis Lua + MySQL 条件更新双防线 | Lua 做高吞吐入口过滤，条件更新做最终正确性兜底 | 分布式锁：请求被串行化，吞吐低，要处理过期与续期 |
| 防重复报名：Lua 判断 + 唯一约束 | 缓存层快速拦截，约束层兜底，Redis 数据丢了也不会重复 | 仅靠缓存判断：缓存可丢可错 |
| 抢票同步落库 | 通过 Lua 的请求量约等于名额数，数据库压力很小，结果即时可见 | MQ 异步下单：要引入"排队中"状态与结果轮询，且带来消息丢失、重复消费等一致性问题，对小名额场景属过度设计 |
| 报名事务先插入、最后更新热点行 | 缩短热点 `event` 行的锁持有时间 | 先更新再插入：锁持有时间覆盖整个事务 |
| 释放事件用事件表 + MQ + 扫描 | 事件不丢、可重放，两条通道共用同一份数据源 | 只靠 MQ：消息丢失或消费者故障时无补救；RocketMQ 事务消息：释放本身是库内状态变更，事件表与业务同事务更直接 |
| 递补幂等 = 认领释放事件（状态条件更新），与业务变更同事务 | 事件本身是“这一个名额”的身份，无论触发多少次只认领成功一次 | “事件 ID + 队首序号”作键：队首处理时才查到，重投时换人，一个名额发给两人 |
| 确认用条件更新 | 把"状态正确 + 未超时"合成一条原子 SQL | 先查后改：存在并发窗口 |
| 释放名额先进入"待分配"，由调度器按活动串行处理 | 防止新请求插队，对排队候补公平 | 直接回流抢票池：实现简单但不公平 |
| 递补串行用数据库行锁（`FOR UPDATE`） | 随事务释放，无过期、续期、误删问题 | Redisson 锁：需处理锁与事务顺序、过期、主从丢锁 |
| Redisson 只用于扫描任务互斥 | "同一时刻只有一个实例执行"的互斥需求，Lua 取代不了 | 不加锁：多实例重复扫描（虽有幂等兜底但浪费） |
| 登录用 Redis token + 双拦截器 | 状态集中、多实例共享、可主动登出；拆两个拦截器保证浏览免登录页面时也续期 | Session：多实例共享麻烦；JWT：难以主动失效 |
| 请求漏斗：限流 → 本地已满标记 → Lua → MySQL | 绝大多数请求注定失败，应在最前面被便宜地挡掉 | 所有请求都进 Redis 与数据库 |
| 确认窗口按距活动开始时间分级 | 太短递补大量过期，太长名额被占着 | 写死固定窗口 |
| 只拆 API 与 Worker 两个进程，不做微服务 | 抢票与后台任务资源占用和故障影响面不同；没有各业务独立扩容的需求 | 完整 SpringCloud 微服务：过度设计 |
| Redis 与 MySQL 不一致时以 MySQL 为准，宁可少卖 | 超卖不可接受，少卖可由对账修复 | 以 Redis 为准：缓存不可靠 |

## 11. 非功能性需求
- 性能：本机环境 500 并发下超员 0、重复报名 0；QPS、平均 RT / P99、错误率以实验记录为准（【X】）；M1–M2 为无鉴权临时基线（仅作功能与趋势参考），正式入表与进简历的基线、v1、v2 对比数据统一在 M9 带鉴权同条件下重跑。
- 一致性与幂等：名额账目恒等式始终成立；最终一致即可（Redis 与 MySQL 以 MySQL 为准）；递补、管理写接口、报名重复请求必须幂等。
- 安全：密码用 BCrypt；token 为不携带信息的随机串；管理接口用服务间令牌；日志不打印密码与 token；输入参数全部校验。
- 可靠性：RocketMQ 消费失败走重试与死信；扫描任务兜底；确认有截止时间并自动超时；Redis 数据可由 MySQL 重新预热。
- 可观测性：日志带 `requestId`、`eventId`、`studentId`；记录压测环境（机器配置、线程数、名额数、版本 tag）；可选暴露抢票请求数、递补处理数、扫描补处理数指标。

## 12. 部署与运行环境
- 依赖组件及版本：MySQL 8.0、Redis 7.x、RocketMQ 5.x（NameServer + Broker）
- 编排方式：`deploy/docker-compose.yml`，依赖与两个应用进程都纳入；应用的 Dockerfile 在 `deploy/`
- 端口规划：app-api → 8080；app-worker → 8081（仅健康检查与指标）；MySQL → 3306；Redis → 6379；NameServer → 9876；Broker → 10911、10909（RocketMQ 5.x Compose 只启 NameServer + Broker，不启 Proxy，避免占用 8081 端口冲突；JVM 堆调小为 NameServer `-Xms128m -Xmx256m`、Broker `-Xms256m -Xmx512m`）
- 配置管理：`application-dev.yml`（本地，不提交，示例见 `application-dev.example.yml`）；`deploy/.env`（不提交，示例见 `.env.example`）；密钥与服务间令牌走环境变量；dev、压测、生产 profile 分开，**压测与生产 profile 禁用请求头身份**。
- 本地启动顺序：Docker Desktop → `docker compose up -d`（MySQL、Redis、RocketMQ）→ 初始化表结构 → app-worker → app-api → 活动预热。

## 13. 里程碑与任务拆分
| 里程碑 | 内容 | 完成标志 |
|---|---|---|
| M0 环境与骨架（阶段 1 第 1 周） | Compose 基础设施、Maven 多模块、建表脚本、统一返回体与异常、`CurrentUser` 抽象（dev 读请求头） | 一条命令拉起依赖；app-api 连通 MySQL 与 Redis；健康检查正常 |
| M1 抢票基线（阶段 1 第 2–3 周） | 活动与报名基础接口；MySQL 条件更新版报名；JMeter 基线脚本；账目核对脚本 | 100 线程抢 10 名额成功数恰为 10；无鉴权临时基线数据入实验记录表（正式对比在 M9 带鉴权重跑） |
| M2 Lua 预扣（阶段 1 第 4–5 周） | 预热、Lua 脚本、DB 失败回补、四数核对、压测 v1 | 500 并发超员 0、重复 0，四个数闭合（无取消/候补阶段口径）；无鉴权临时数据入表 |
| M3 报名状态机（阶段 3 第 1 周） | 状态流转表、StateService、取消、重报、历史表、签到 | 全矩阵单测通过，重报不新增行 |
| M4 候补队列（阶段 3 第 1 周） | 加入候补、序号、取消候补、位次查询 | 200 并发加入候补，序号唯一有序 |
| M5 释放事件与事件通道（阶段 3 第 2 周） | 事务内写释放事件、MQ 发布与消费、`promote` 基础版 | 取消一个名额后队首变 NOTIFIED；无候补时名额回流且 DB 与 Redis 同步 |
| M6 幂等、确认、窗口分级（阶段 3 第 3 周） | 释放事件认领、确认条件更新、分级窗口、待分配串行 | 候补至少 2 人时重复处理 k 次只递补一人；并发确认 100 次只一次成功 |
| M7 扫描兜底与管理接口（阶段 3 第 4 周） | 两类扫描、过期处理、Redisson 锁、管理接口、对账异常接口 | 丢 MQ 消息后扫描补上递补；管理写接口幂等；双 Worker 只有一个在扫描 |
| M8 双进程、鉴权与联调（阶段 3 第 5 周） | API 与 Worker 拆分、登录鉴权、Compose 整合、端到端脚本 | 一条命令启动全部服务；脚本跑通；未登录返回 401 |
| M9 实验一：分阶段压测（阶段 4 第 1–2 周） | token 数据准备、基线 / v1 / v2 压测、瓶颈分析 | 数据完整可复现；500 并发超员与重复均为 0 |
| M10 实验二：幂等性验证（阶段 4 第 3–4 周） | MQ 重投、双通道并发、确认并发、确认与超时竞争、连续递补、窗口分级、双 Worker | 全部场景自动化通过，连续 3 次一致 |
| M11 实验三：故障与兜底（阶段 4 第 5–6 周） | 重新预热与对账修复任务；事件丢失、Worker 宕机、Redis 重启验证 | 三类故障通过，补救耗时已记录 |
| M12 收尾（阶段 4 第 7–8 周） | 监控（可选）、README、简历回填、面试素材 | 简历中【X】全部替换；新环境按 README 能跑起来 |

**砍的顺序**（时间不够时从上往下）：Prometheus + Grafana → v2 中的限流与黑名单（保留本地已满标记）→ 并发阶梯的 1000 档 → 扫描任务分布式锁 → 活动开始后剩余名额的处理细节 → 登录增强项。**不能砍**：Lua + 条件更新双防线、递补幂等、确认条件更新、实验二、身份由服务端解析。

## 14. 风险与待决问题
**已确认决策（2026-12-23）**：
- `groupId` 定为 `com.slotflow`；Spring Boot 锁定 `3.3.13`（配套 `MyBatis-Plus 3.5.9`、`Redisson 3.37.0`、`rocketmq-spring-boot-starter 2.3.1`）；代码检查/格式化工具 M0 暂不配置。
- 活动开始后停止递补，名额不再回流；爽约仅由运营在签到截止前通过 `/admin/mark-noshow` 标记才释放。
- `PENDING_CHECKIN` 由 Worker 定时任务在活动开始前 30 分钟（可配置）统一触发迁移。
- 候补序号 `seq` 用 `event.next_seq` 事务内原子自增领取。
- 扫描任务默认阈值：`PENDING` 释放事件超过 30 秒视为需要补处理，扫描间隔 15 秒（均做成配置项）。
- 异步落库对照实验 v3 先标记为“可选后置”，主线（M0–M11）完成后再决定是否补做。

**当前风险**：
- 风险：M0–M2 若在寒假前未完成会挤占 M5–M8；M8 因加入鉴权明显偏重（先做最简版，续期优化与失败限制后置）。
- 风险：本机资源不足（MySQL + Redis + RocketMQ + 两个应用），压测数据偏保守，需调小各组件内存并如实记录机器配置。
- 风险：递补事务与抢票争抢 `event` 行，压测中需观察对抢票 P99 的影响；明显时把"串行锁"与"名额计数"拆开。
- 风险：账目恒等式被并发破坏——先写并发测试复现，再改代码，不要靠加锁堵漏洞。

## 15. 术语表
| 术语 | 含义 |
|---|---|
| 名额 / 可抢名额 | `event.remaining`，抢票请求可以直接占用的名额 |
| 待分配名额 | `event.pending_slots`，已释放但尚未分给候补或回流的名额 |
| 释放事件 | `release_event`，取消、爽约或确认超时产生的"名额释放"记录，递补的唯一依据 |
| 递补（promote） | 把释放的名额发给候补队首，状态由 WAITING 变为 NOTIFIED |
| 确认窗口 | 候补被递补后必须确认的时间限制，由 `deadline` 表示 |
| 事件通道 / 兜底通道 | MQ 消息驱动的递补 / 定时扫描未处理事件的递补 |
| 幂等键 / 事件认领 | 递补靠认领释放事件（PENDING → PROCESSED）；管理写接口靠 `Idempotency-Key` |
| 账目恒等式 | 名额总数等于有效报名、已通知候补、待分配、可抢四部分之和 |
| 四数闭合 | 名额总数、报名记录数、DB 剩余、Redis 剩余相互核对一致 |
| 条件更新 | 把前置条件写进 `WHERE` 的 `UPDATE`，按影响行数判断成败 |
