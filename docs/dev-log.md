# 开发日志（dev-log）

## 2026-12-24 M0 环境与骨架
- **背景**：初始化 `slotflow` 多模块 Maven 骨架、基础设施 Compose、核心建表 SQL、`common` 基础能力以及 `app-api` / `app-worker` 最小启动模块。
- **关键决策**：
  - 锁定 `groupId=com.slotflow`、JDK 17、Spring Boot `3.3.13`、`mybatis-plus-spring-boot3-starter 3.5.9`、`redisson-spring-boot-starter 3.37.0`、`rocketmq-spring-boot-starter 2.3.1`。
  - RocketMQ 5.3.1 在 Compose 中仅启动 NameServer + Broker（不启 Proxy），避开与 `app-worker` 的 `8081` 端口冲突，并调小 JVM 堆内存。
  - `deploy/docker-compose.yml` 使用 `${MYSQL_PORT:-3306}:3306`，避免与本机已安装的 MySQL 8.0 冲突。
  - `app-worker` 显式通过 `@ComponentScan` 排除业务 `controller` 包；`CurrentUser` 接口放 `common`，仅在 `dev` profile 下装配读请求头 `X-Student-Id` 的实现。
- **问题与排查**：
  - 检查本机环境发现 `3306` 端口已被占用（PID 9920），Docker Desktop 尚未启动引擎；已先完成代码骨架与单元验证，待 Docker Desktop 启动后验证 Compose 与 `/health` 实时连通性。
- **验证数据**：
  - `mvn clean install`：11/11 模块 `BUILD SUCCESS`（总耗时 `02:12 min`）。
  - 单元测试：`com.slotflow.common.ResultAndExceptionTest` 5/5 通过；`com.slotflow.api.HealthControllerTest` 2/2 通过。
  - Compose 与实时 `/health` 连通性（2026-12-24 实测通过）：
    - `slotflow-mysql`（MySQL 8.0, 3306）：`healthy`，`slotflow` 库 7 张表已初始化完成（`admin_idempotency`、`enrollment`、`enrollment_history`、`event`、`release_event`、`student`、`waitlist`）。
    - `slotflow-redis`（Redis 7.4-alpine, 6379）：`healthy`，`PONG`。
    - `slotflow-rmqnamesrv`（9876）+ `slotflow-rmqbroker`（10911/10909）：`boot success` 注册到 `rmqnamesrv:9876`。
    - `app-api`（8080 `/health`）：`{"code":0,"msg":"ok","data":{"service":"app-api","mysql":"UP","redis":"UP","status":"UP"},"requestId":"504d91feab804afdab1cc7dab8b7855e"}`。
    - `app-worker`（8081 `/health`）：`{"code":0,"msg":"ok","data":{"service":"app-worker","status":"UP"},"requestId":"d42b3dfbb3204f85ad21530612335375"}`。
