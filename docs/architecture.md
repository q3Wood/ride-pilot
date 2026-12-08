# RidePilot 系统架构设计文档

> **RidePilot** 是一个面向网约车出行场景的全栈智能调度与高并发系统，采用 **Java 高并发业务底座 + Python LangGraph 智能体编排** 的异构微服务架构。

---

## 1. 系统整体架构

```text
+-------------------------------------------------------------------+
|                   Frontend (Vue 3 + TypeScript :5173)             |
|            乘客下单与 AI 对话端  |  司机抢单池与位置上报端            |
+---------------------------------+---------------------------------+
                                  | HTTP / SSE
                                  v
+-------------------------------------------------------------------+
|              Backend (Java 21 + Spring Boot 4 :8080)              |
|  - 业务与鉴权：用户/订单 CRUD、统一上下文 (UserContext)、JWT 拦截器   |
|  - 高并发底座：GEO 派单、Lua 原子抢单、ZSet 延迟取消、分布式锁、缓存一致性 |
+-----------------+-------------------------------+-----------------+
                  |                               |
     MyBatis-Plus |                               | HTTP (RestClient)
                  v                               v
+---------------------------------+   +-----------------------------+
|         核心数据存储层            |   |  AI Service (Python :8000)  |
|  - MySQL 8.0 (ride_pilot :3306) |   |  FastAPI + LangGraph        |
|  - Redis 7.x (:6379)            |   |  - 意图路由 & 多 Agent 编排  |
+---------------------------------+   |  - HITL 下单人工确认断点      |
                  ^                   |  - 对话记忆 & RAG 混合检索    |
                  |                   +--------------+--------------+
                  |                                  |
                  +--- (通过 Java 内部接口读写业务数据) +
                     *注：Python 不直连 MySQL 修改核心订单表*
```

---

## 2. 服务划分与职责边界

| 模块 | 目录 | 技术栈 | 默认端口 | 核心职责 |
| :--- | :--- | :--- | :--- | :--- |
| **前端应用** | `frontend/` | Vue 3 + TypeScript + Vite | `5173` | 乘客端（下单/查单/AI对话）、司机端（上线/位置上报/抢单池） |
| **核心业务后端** | `backend/` | Java 21 + Spring Boot 4 + MyBatis-Plus 4 | `8080` | 订单状态机、Redis 高并发控制、统一鉴权、向前端聚合提供 API |
| **智能体服务** | `ai-service/` | Python + FastAPI + LangGraph | `8000` | 意图分类路由、ReAct/StateGraph 工具调用、HITL 确认断点、RAG |
| **关系型数据库** | Docker / WSL | MySQL 8.0 (`ride_pilot`) | `3306` | 用户、网约车订单、工单、常用地址等核心业务数据持久化 |
| **缓存与高并发** | Docker / WSL | Redis 7.x | `6379` | 司机 GEO 坐标池、Lua 抢单锁、ZSet 超时队列、热数据缓存与会话状态 |

---

## 3. 核心技术设计摘要

### 3.1 订单与高并发设计（Java + Redis 7）

**订单状态机**：`10-创建` -> `20-司机接单` -> `30-司机到达` -> `40-行程中` -> `50-完成待支付` -> `60-已支付`（异常分支：`90-已取消`，`cancel_role = 3` 表示系统超时取消）。

**实际落地的 Redis Key（统一定义在 `common/RedisConstants.java`）**：

| Key / 前缀 | 数据结构 | TTL | 用途 |
| :--- | :--- | :--- | :--- |
| `rp:driver:geo` | GEO (ZSet) | 无 | 司机实时经纬度池 |
| `rp:driver:hb:{driverId}` | String | 60 秒 | 成员级心跳，解决 GEO 无法对单个成员设 TTL 的问题 |
| `rp:order:pool:{orderId}` | Hash | 1800 秒 | 待抢单信息（`status` / `userId` / `driverId`） |
| `rp:order:pool:ids` | Set | 无 | 待抢订单 ID 集合，供司机端拉取订单池 |
| `rp:order:delay:cancel` | ZSet | 无 | 超时未接单延迟队列，`score` 为到期毫秒时间戳 |
| `rp:order:detail:{orderId}` | String (JSON) | 300 + 0~120 秒抖动 | 订单详情缓存 |
| `rp:lock:order:detail:{orderId}` | String | 10 秒 | 缓存重建互斥锁，value 为 UUID |
| `rp:login:token:{userId}` | String | 7 天（预留） | Phase 4 登录 Token 缓存前缀 |

1. **GEO 派单 + 成员级心跳（Phase 2.1）**：司机上报位置时 `GEOADD rp:driver:geo 经度 纬度 司机ID`，同时 `SET rp:driver:hb:{driverId} "1" EX 60`；附近检索先按半径取候选（多取一倍），再一次 `MGET` 批量校验心跳，过滤心跳过期的「僵尸司机」并从 GEO 池惰性清理。
2. **Lua 原子抢单（Phase 2.2）**：`resources/lua/grab_order.lua` 将「订单是否存在 → 状态是否仍为 `10` → 是否乘客本人 → `HSET status=20, driverId` → `SREM` 移出待抢池」合并为一条原子命令，返回 `1/0/-1/-2`；Lua 成功后服务端再以 `orderId + status=10` 为条件回写 MySQL，并发下仅一个司机成功。
3. **ZSet 延迟队列（Phase 2.3）**：下单时以 `score = 当前毫秒时间戳 + 60 秒` 写入 `rp:order:delay:cancel`；`OrderTimeoutTask` 每 5 秒 `ZRANGEBYSCORE 0 ~ now LIMIT 0 50`，用 `ZREM` 原子抢占（多实例只有赢家处理），再带 `status=10` 条件更新 MySQL 为 `90-已取消`、`cancel_role=3`、`cancel_reason="超时未接单，系统自动取消"`，并清理抢单池与缓存。
4. **缓存三兄弟 + 分布式锁 + 一致性（Phase 2.4）**：通用组件 `utils/RedisCacheHelper.queryWithMutex(...)` 以泛型 + `Function` 回调封装全链路——空值 `"NULL"` 缓存 120 秒防穿透；`SET NX EX 10` + UUID + DCL 二次查缓存防击穿；基础 300 秒 + 0~120 秒随机抖动 TTL 防雪崩；`resources/lua/unlock.lua` 校验 UUID 后安全释放锁，避免误删他人锁；`evictWithDoubleDelete(...)` 在 `cancelOrder` / `grabOrder` / `processExpiredOrders` 更新 MySQL 成功后执行「先删缓存 + 延迟 300ms 再删」，保证 `getOrderDetail` 不脏读。

### 3.2 智能体协作边界（Python LangGraph <-> Java）
1. **职责解耦**：Java 专注高并发交易安全性，Python 专注复杂的 LLM 状态机与 RAG 生态。
2. **单一数据源（Single Source of Truth）**：LangGraph 中的业务工具（如下单、查单、取消订单）通过 `httpx` 调用 Java 后端内部接口完成操作，不直接操作 MySQL 订单表。
3. **HITL 确认断点**：涉及创建订单、取消订单等高风险写操作时，利用 LangGraph 的 `interrupt()` 挂起图状态并保存至 Checkpointer，待前端用户确认后再恢复执行。

### 3.3 认证与鉴权演进（预留设计）
* **开发期（Phase 1~3）**：暂跳过复杂登录，统一通过 `UserContext`（`ThreadLocal`）维护当前请求用户，Mock 拦截器优先读取请求头 `X-User-Id`（缺省回落至测试用户）。
* **完整期（Phase 4）**：接入 `/api/auth/login` 与 `/api/auth/register`，通过 `AuthInterceptor` 校验 JWT/Redis Token 后注入 `UserContext`，核心业务层代码零改动。

---

## 4. 项目目录结构

```text
ride-pilot/
├── backend/                               # Java 21 + Spring Boot 4 后端
│   ├── src/main/java/com/ridepilot/backend/
│   │   ├── client/                        # 调用 Python ai-service 的 HTTP 客户端
│   │   ├── common/                        # Result、全局异常处理、常量定义
│   │   ├── config/                        # Redis、MyBatis-Plus、WebMvc、Swagger 配置
│   │   ├── controller/                    # RESTful 接口层
│   │   ├── dto/                           # 请求入参 DTO
│   │   ├── entity/                        # 数据库实体 (PO)
│   │   ├── enums/                         # 订单状态、取消方、角色等枚举
│   │   ├── interceptors/                  # 鉴权 / Mock 上下文拦截器
│   │   ├── mapper/                        # MyBatis-Plus Mapper
│   │   ├── service/impl/                  # 业务逻辑层
│   │   ├── utils/                         # 雪花算法、时间、Redis 工具等
│   │   └── vo/                            # 响应视图 VO
│   └── src/main/resources/
│       ├── lua/                           # Redis Lua 原子脚本
│       ├── mapper/                        # MyBatis XML 映射
│       └── sql/                           # schema.sql 初始化脚本
├── ai-service/                            # Python FastAPI + LangGraph 服务
│   ├── app/
│   │   ├── api/                           # FastAPI 路由 (/chat, /rag 等)
│   │   ├── core/                          # 配置、LLM 客户端初始化
│   │   ├── graphs/                        # LangGraph StateGraph 编排与断点恢复
│   │   ├── agents/                        # 意图路由及各领域 Agent
│   │   ├── tools/                         # 调 Java 接口与外部地图/天气的工具封装
│   │   ├── rag/                           # 混合检索（向量 + 关键词/BM25）
│   │   ├── memory/                        # Checkpointer 与短期/长期记忆管理
│   │   └── schemas/                       # Pydantic 请求/响应模型
│   └── tests/                             # 智能体与工具单元测试
├── frontend/                              # Vue 3 + TypeScript 前端（脚手架初始化）
├── docker/                                # docker-compose.yml 环境编排
└── docs/                                  # 架构设计、接口文档、压测报告
```

---

## 5. 数据库设计演进

* **已建表（Phase 1，详见 `backend/src/main/resources/sql/schema.sql`）**：
  * `rp_user`：用户主表（含乘客 `USER`、司机 `DRIVER`、管理员 `ADMIN` 角色及雪花业务 ID）。
  * `rp_ride_order`：网约车订单主表（含订单状态机、全链路时间轴、起终点经纬度与预估/实付费用）。
* **后续按需扩展表（Phase 3~4）**：
  * `rp_user_poi`：用户常用地址/收藏点。
  * `rp_chat_session` / `rp_chat_message`：前端历史会话列表展示（如有需要）。
  * `rp_ticket` / `rp_ticket_chat`：售后工单与沟通记录。

---

## 6. 分阶段开发路线图

- [x] **Phase 1**：搭建 `backend` 基础骨架、统一响应/异常处理、`MockAuthInterceptor`，完成 `rp_user` 与 `rp_ride_order` 的下单、查单、取消基础闭环。
- [x] **Phase 2（已落地）**：攻克 Redis 高并发（司机 GEO 位置池 + 成员级心跳、Lua 原子抢单、ZSet 超时延迟取消、缓存三兄弟 + 分布式锁 + 延迟双删一致性）并完成本地并发抢单验证。
- [ ] **Phase 3**：搭建 `ai-service`（FastAPI + LangGraph），实现多 Agent 意图路由、Tool Calling 联动 Java 下单/查单、HITL 确认断点与 RAG 混合检索。
- [ ] **Phase 4**：初始化 `frontend` Vue 3 联调核心页面，补全正式 JWT 登录鉴权、工单/常用地址等扩展模块并整理压测报告。
```
