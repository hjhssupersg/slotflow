# AGENTS.md

## 1. 项目概述
- 项目名称：slotflow（校园活动名额分配与候补调度后端，系列项目一）
- 一句话简介：解决热门活动开放瞬间的并发抢票，以及满员后"释放→递补→确认"循环的确定性问题（零超员、不重复报名、不重复递补）。
- 核心技术栈：Java 17、Spring Boot、MyBatis-Plus、MySQL 8、Redis（Lua、Redisson）、RocketMQ、Docker Compose、JMeter
- 项目性质：简历项目。代码要能在面试里讲清楚；压测与实验数据必须真实，没跑出来的数字一律写【X】，不得编造。
- 所属系列：项目二（Agent 管控层）、项目三（审批面板）会调用本项目的管理接口，契约见 DESIGN.md 第 8 节，不得擅自改动。
- 必读文档：设计见 @DESIGN.md，进度见 @PROGRESS.md

## 2. 环境与常用命令
- 操作系统 / 终端：Windows + PowerShell；Docker Desktop（WSL2 后端）需先启动
- 运行时与版本：JDK 17、Maven 3.9.x
- 包管理 / 构建工具：Maven 多模块（根目录 `pom.xml`）
- 构建（项目根目录）：`mvn -DskipTests clean install`
- 启动依赖服务（项目根目录）：`docker compose -f deploy/docker-compose.yml up -d`
- 停止依赖服务：`docker compose -f deploy/docker-compose.yml down`
- 启动 API 进程（开发模式）：`mvn -pl app-api -am spring-boot:run "-Dspring-boot.run.profiles=dev"`
- 启动 Worker 进程（开发模式）：`mvn -pl app-worker -am spring-boot:run "-Dspring-boot.run.profiles=dev"`
- 运行全部测试：`mvn test`
- 运行单个测试类：`mvn -pl enroll -am test "-Dtest=EnrollServiceTest" "-Dsurefire.failIfNoSpecifiedTests=false"`（`-pl` 后换成对应模块）
- 压测：`jmeter -n -t jmeter/enroll.jmx -l jmeter/results/run.jtl`（本机需安装 JMeter 5.6.x，结果目录不提交）
- 代码检查 / 格式化：M0 暂不配置（已确认，后续按需加 Spotless）
- 环境变量与配置：`application-dev.example.yml` 复制为 `application-dev.yml`（不提交）；`deploy/.env.example` 复制为 `deploy/.env`（不提交）。必须自己设置：`MYSQL_ROOT_PASSWORD`、`SERVICE_TOKEN`（管理接口服务间令牌）。

## 3. 目录结构
```
common/       统一返回体、全局异常、错误码、ID 工具、RedisKeys 常量、CurrentUser 接口
state/        状态机（报名记录、候补记录）：状态流转表与条件更新入口
auth/         登录、token、双拦截器、UserHolder（实现 CurrentUser）
enroll/       活动预热、Lua 抢票、取消、签到
waitlist/     候补队列、确认、递补 promote、超时过期处理
release/      释放事件表、事件发布（MQ）
scheduler/    只负责触发：MQ 消费者、定时扫描、Redisson 锁（仅 app-worker 依赖）
admin/        管理接口（只读、带幂等键的写接口，供项目二三调用）
app-api/      API 进程启动模块：依赖 auth、enroll、waitlist、admin，不写业务
app-worker/   Worker 进程启动模块：只直接依赖 scheduler，排除业务 controller
deploy/       docker-compose.yml、Dockerfile、.env.example
sql/          建表与初始化脚本
jmeter/       压测脚本与数据文件
docs/         实验记录表、开发日志、README 素材
```
- 新文件放置规则：入口接口放各模块的 `controller`，业务逻辑放 `service`，数据访问放 `mapper`；跨模块共用的放 `common`。
- 不确定放哪时先问，不要自行新建顶层目录。

## 4. 编码规范
- 命名：包名 `com.slotflow.<module>`（`groupId` 为 `com.slotflow`）；表名 snake_case 单数；状态用枚举类，库里存枚举名字符串。
- 分层与职责：Controller 只做参数校验与转发；业务在 Service；Mapper 只做数据访问。**报名与候补状态的变更只能通过 `state` 模块的 `StateService`**，业务代码里禁止直接写 `UPDATE ... SET status`。
- 身份：业务代码一律通过 `CurrentUser` 取当前学生；任何学生接口都不接收 `student_id` 参数。
- 条件更新：所有"先判断再修改"一律写成条件更新（`WHERE` 里带前置条件），按影响行数判断成败，不得先查后改。
- 错误处理：业务错误抛 `BizException(ErrorCode)`，由全局异常处理器转换为统一返回体；禁止吞异常、禁止 `catch (Exception) {}` 空处理。
- 日志：SLF4J。关键链路带 `requestId`、`eventId`、`studentId`；禁止打印密码、token、服务间令牌。
- 常量与魔法值：Redis key 统一放 `common` 的 `RedisKeys`；错误码统一放 `ErrorCode`；MQ topic、tag 统一放常量类。
- 注释与文档：并发关键点（Lua、条件更新、行锁、幂等键）必须写"为什么这样做"；不写显而易见的注释。
- 数据库 / 接口约定：禁止拼接 SQL；接口统一返回格式、错误码见 DESIGN.md 第 8 节。

## 5. 硬性约束（红线）
- 不得擅自引入新依赖、升级依赖版本或替换技术选型，需要时先提出并说明理由。
- 不得做大范围重构或重命名；只改当前任务涉及的文件。
- 不得修改 DESIGN.md 中已确定的决策；发现问题先提出，确认后再同时改文档和代码。
- 不得删除或跳过已有测试来"让测试通过"。
- 不得把密钥、密码、令牌、连接串写进代码或提交到 Git；一律走环境变量或未提交的本地配置。
- 不得执行破坏性操作（删库、清空数据、`git push --force`、删除大量文件）而不先征得同意。
- 抢票主链路不得使用分布式锁；防超员与防重复只能靠 Lua 原子判断 + MySQL 条件更新 + 唯一约束。
- 报名事务内必须**先插入报名记录，最后更新 `event` 行**（缩短热点行锁持有时间），不得调换顺序。
- 递补（`promote`）事务内不得做任何远程调用（发 MQ、调外部接口等放到事务提交之后）。
- 除 `app-worker` 外任何模块不得依赖 `scheduler`，否则 API 进程会启动消费者和扫描任务。
- Redisson 只允许用于 Worker 扫描任务的互斥；锁不得作为正确性依据，正确性靠释放事件认领、行锁与条件更新。
- 名额账目恒等式不得被破坏（见 DESIGN.md 第 7 节）；任何改动名额相关逻辑的任务，都要说明它如何维持这条等式。
- Redis 与 MySQL 不一致时以 MySQL 为准；设计方向是"宁可少卖，不能超卖"。
- 管理写接口必须要求 `Idempotency-Key`，执行前重新校验前置状态。
- 实验与压测数据不得造假；没跑出来的结果保留【X】。

## 6. AI 工作方式
1. **开工前先读**：先读 AGENTS.md、DESIGN.md、PROGRESS.md，用几句话复述"当前状态和下一步"，确认无误后再动手。
2. **先方案后代码**：动手前给出简短方案（涉及哪些文件、怎么改、有无风险），等我确认。
3. **小步前进**：一次只做一个模块 / 一个任务，改动保持小而可审查；超出当前任务范围的改动先说明。
4. **不确定就问**：需求或设计细节不明确时直接提问，不要自行假设；DESIGN.md 第 14 节列出的待决问题必须先问我。
5. **先解释再修复**：遇到报错先说明原因，再修；不要盲目反复试错。
6. **讲清楚决策**：每完成一个模块，简述关键设计决策和备选方案（便于我理解、复习、面试讲述），并在 `docs/dev-log.md` 记一条"问题、排查、解决、数据"。
7. **如实汇报**：没跑过的测试不说"已通过"；做不到的事直说，不要假装完成。

## 7. 测试要求
- 必须有测试的改动：抢票主链路、状态机流转、递补与幂等、确认窗口、扫描任务、管理接口、鉴权拦截器。
- 并发正确性先用小规模自动化测试证明（线程池 + `CountDownLatch`），再上 JMeter 看性能；压测发现的错误要先在并发测试里复现，再修。
- 必须覆盖的场景：重复提交、并发同一资源、依赖失败（DB 失败回补 Redis、MQ 消息丢失）、权限不足（未登录 401）。
- 新增接口至少一个正常用例和一个异常用例。
- 修复 Bug 时先补一个能复现问题的测试，再修。
- 每个并发类测试结束后都要校验名额账目恒等式。
- 测试命令见第 2 节，提交前必须全部通过。

## 8. 已知陷阱（持续追加）
- Lua 里"判断 + 扣减 + 记录用户"必须在同一个脚本中，拆开会失去原子性；脚本要短，不要在里面做复杂计算。
- 递补幂等不能用"释放事件 ID + 队首候补序号"作键：重投时队首已换人，会把一个名额发给两人。必须认领释放事件本身（PENDING → PROCESSED），测试时候补至少 2 人。
- PowerShell 下 Maven 的 `-D` 参数必须加引号（如 `"-Dtest=XxxTest"`），否则会被拆开。
- Windows 下需先启动 Docker Desktop，容器服务才能被本机访问。
- RocketMQ 默认内存配置较大，在本机的 Compose 里要调小 NameServer 与 Broker 的 JVM 堆。
- ThreadLocal 必须在拦截器的 `afterCompletion` 清理，否则线程复用会串号。
- 本地"已满"标记只在所在进程的内存里，Worker 清不到 API 的标记，只能靠短过期失效。
- Worker 经 `waitlist` 间接带入 controller 类，启动类要排除它们。
- 候补表 `(event_id, student_id)` 唯一，重新排队要更新原行并领新 `seq`，插新行会报唯一键冲突。
- 唯一约束冲突不是错误：应区分当前行状态——有效报名（`ENROLLED`/`PENDING_CHECKIN`/`CHECKED_IN`）转换为"已报名（1002）"幂等返回并回补 Redis；`CANCELLED` 则通过 `StateService` 条件更新重报（`retry_count + 1`），最后再扣减 `event.remaining`。
- Redis `users` 集合的移除/加入与库存回流等写操作必须放在 DB 事务提交后（`afterCommit`），否则 DB 回滚会造成缓存与库不一致；提交后写 Redis 失败只记 ERROR 日志并留待对账/重新预热修复。
- RocketMQ 5.x 默认 Proxy 模式占用 `8081` 端口，与 `app-worker` 冲突；Compose 中只启 NameServer + Broker（不启 Proxy），并映射 `10911` 和 `10909`。
- `release` 模块只放 MQ Producer，所有 Consumer 统一放 `scheduler`，确保 `app-api` 不会误启动消费者。
- 释放事件发布失败只记日志，不能回滚业务，由扫描任务兜底。
- 压测前后各跑一次账目核对（名额总数、报名记录数、DB 剩余、Redis 剩余）。
- 压测时基线、v1、v2 必须都带鉴权，数据才有可比性。
- Windows 本机装有 `MySQL80` 时默认 `Auto` 开机自启并占用 `3306`，与 Docker MySQL 冲突（已改为 `Manual` 并停止；若不想停可在 `deploy/.env` 设 `MYSQL_PORT=3307`）。
- PowerShell 5.1 下 `docker exec ... sh -c 'mysql -e "SHOW TABLES;"'` 容易因引号被剥离报 `ERROR 1064`，改为管道 `'SHOW TABLES;' | docker exec -i ...` 或 `-it` 交互登录。
- （踩坑后在此追加）

## 9. Git 与提交约定
- 分支策略：`main` 保持可运行；每个任务从 `main` 拉 `feature/<里程碑>-<简述>` 分支；每个里程碑合并后打 tag（如 `m3-state-machine`）。
- 提交信息格式：`<类型>(<范围>): <简述>`，类型取 feat / fix / refactor / docs / test / chore。
- 一次提交只做一件事，不要把无关改动混在一起。
- 不要提交：`target/`、`application-dev.yml`、`deploy/.env`、`jmeter/results/`、IDE 配置（确认 `.gitignore` 已包含）。

## 10. 文档同步规则
- 架构、数据模型、接口、模块职责发生变化时，**同一次任务内**更新 DESIGN.md。
- 每次任务结束时更新 PROGRESS.md：已完成、下一步、遗留问题、新踩的坑。
- 新踩的坑同步追加到本文件第 8 节。

## 11. 完成的定义 / 提交前检查
一个任务只有满足以下全部条件才算完成：
- [ ] 构建通过，无新增警告
- [ ] 测试全部通过，新逻辑有对应测试
- [ ] 名额账目恒等式在相关测试结束后成立
- [ ] 没有硬编码的密钥或连接信息
- [ ] DESIGN.md、PROGRESS.md 已同步
- [ ] 改动范围没有超出任务本身
- [ ] 已向我汇报：改了什么、为什么、有哪些风险或遗留问题
