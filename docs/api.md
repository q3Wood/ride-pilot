# Ride-Pilot 后端接口文档 - V1.0

## 通用约定

- **基础路径**：`/api`
- **数据格式**：`application/json`
- **通用响应结构**：所有接口统一返回 `Result<T>` 包装结构。

```json
{
  "code": 0,           // 业务状态码：0-成功，1-通用业务失败
  "message": "操作成功", // 提示文本
  "data": { ... }      // 真实业务载荷
}
```

- **全局状态码约定**：
  - `code: 0`：操作成功
  - `code: 1`：通用业务错误（参数校验不通过、订单不存在、状态不允许取消等）
  - `code: 401`：未登录或凭证失效（预留，当前 Mock 鉴权阶段未启用）
  - `code: 403`：权限不足（预留，当前 Mock 鉴权阶段未启用）
  - `code: 500`：系统内部未知异常（兜底异常处理器返回「系统繁忙，请稍后再试！」）

- **当前鉴权方式（开发期 Mock）**：
  - 由 `MockAuthInterceptor` 从请求头读取用户身份，写入 `UserContext`，Controller / Service 通过 `UserContext.getUserId()` 获取当前用户。
  - 请求头 `X-User-Id`：模拟用户 ID，**不传默认 `1001`**（测试乘客）。
  - 请求头 `X-Role`：模拟角色，**不传默认 `USER`**。
  - 接入真实 JWT 后，本段约定将替换为 `Authorization: Bearer <Token>`。

- **订单状态枚举**（`order_status`）：

| code | 含义 |
| :--- | :--- |
| 10 | 已创建（待接单） |
| 20 | 司机已接单 |
| 30 | 司机已到达 |
| 40 | 行程中 |
| 50 | 已完成待支付 |
| 60 | 已支付 |
| 90 | 已取消 |

- **车辆类型**（`vehicle_type`）：`1`-快车（默认）、`2`-优享、`3`-专车。
- **取消方**（`cancel_role`）：`1`-乘客取消、`2`-司机取消、`3`-系统超时取消。
- **金额与距离**：`est_distance` / `est_price` 等为 `BigDecimal`，以 JSON 数字返回；`orderId`、`userId`、`driverId` 因 `@JsonFormat(shape = STRING)` 以 **字符串** 返回，防止前端精度丢失。时间为 `LocalDateTime`，以 ISO 字符串返回（如 `2026-12-07T13:30:00`）。

### Phase 1~2 接口总览（共 16 个）

> 所有接口均返回 `Result<T>` 包装结构；下表 `data` 列为 `Result.data` 的实际类型。`X-User-Id` 由 `MockAuthInterceptor` 读取，**不传默认 `1001`**（测试乘客）；司机相关接口请显式传司机 ID（如 `2001`）。

| 阶段 | 方法 | URL | 入参 | 出参 (`data`) | `X-User-Id` |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Phase 1 | `POST` | `/api/orders` | Body: `OrderCreateDTO` | `OrderVO` | 可选（乘客，默认 1001） |
| Phase 1 | `GET` | `/api/orders` | Query: `orderStatus`、`pageNum=1`、`pageSize=10` | `PageResult<OrderVO>` | 可选（当前用户） |
| Phase 1 | `GET` | `/api/orders/{orderId}` | Path: `orderId` | `OrderVO` | 可选（本人或接单司机） |
| Phase 1 | `POST` | `/api/orders/{orderId}/cancel` | Path: `orderId`；Body(可选): `OrderCancelDTO` | `OrderVO` | 可选（须为下单乘客本人） |
| Phase 2 | `GET` | `/api/orders/pool` | 无 | `List<OrderVO>` | 可选（司机传司机 ID） |
| Phase 2 | `POST` | `/api/orders/{orderId}/grab` | Path: `orderId` | `OrderVO` | **司机 ID（如 2001）** |
| Phase 2 | `POST` | `/api/orders/estimate` | Body: `PriceEstimateDTO` | `PriceEstimateVO` | 可选（任意用户） |
| Phase 2 | `GET` | `/api/orders/driver/current` | 无 | `OrderVO`（无进行中订单时为 `null`） | **司机 ID（如 2001）** |
| Phase 2 | `POST` | `/api/orders/{orderId}/arrive` | Path: `orderId` | `OrderVO` | **司机 ID（如 2001）** |
| Phase 2 | `POST` | `/api/orders/{orderId}/start` | Path: `orderId`；Body: `OrderStartDTO` | `OrderVO` | **司机 ID（如 2001）** |
| Phase 2 | `POST` | `/api/orders/{orderId}/finish` | Path: `orderId`；Body(可选): `OrderFinishDTO` | `OrderVO` | **司机 ID（如 2001）** |
| Phase 2 | `POST` | `/api/orders/{orderId}/pay` | Path: `orderId` | `OrderVO` | 可选（须为下单乘客本人） |
| Phase 2 | `POST` | `/api/drivers/location` | Body: `DriverLocationDTO` | `null` (`Result<Void>`) | **司机 ID（如 2001）** |
| Phase 2 | `POST` | `/api/drivers/offline` | 无 | `null` (`Result<Void>`) | **司机 ID（如 2001）** |
| Phase 2 | `GET` | `/api/drivers/nearby` | Query: `lng`、`lat`、`radiusKm=5.0`、`limit=10` | `List<NearbyDriverVO>` | 可选（任意用户） |
| 开发探针 | `GET` | `/api/test` | 无 | `Long`（当前用户 ID） | 可选（默认 1001） |

---

## 1. 网约车订单模块接口 (Order)

> **模块基础路径**：`/api/orders`
> **全局响应结构**：所有接口统一返回 `Result<T>` 包装结构。
> **核心业务约束**：当前用户 ID 从 `X-User-Id` 请求头获取；订单号 `orderId` 为 MyBatis-Plus 雪花算法生成的业务 ID。

### 通用返回对象 `OrderVO`

| 字段名 | 类型 | 是否必须 | 备注 |
| :--- | :--- | :--- | :--- |
| orderId | string | 必须 | 业务订单号（雪花 ID），JSON 中为字符串 |
| userId | string | 必须 | 下单乘客用户 ID |
| driverId | string | 否 | 接单司机 ID，未接单时为 `null` |
| vehicleType | number | 必须 | 车辆类型：1-快车，2-优享，3-专车 |
| isReservation | number | 必须 | 是否预约单：0-否，1-是 |
| isExpedited | number | 必须 | 是否加急：0-否，1-是 |
| safetyCode | string | 否 | 4 位上车核销安全码 |
| orderStatus | number | 必须 | 订单状态码 |
| orderStatusDesc | string | 必须 | 订单状态中文描述 |
| cancelRole | number | 否 | 取消方：1-乘客，2-司机，3-系统 |
| cancelReason | string | 否 | 取消原因 |
| startAddress | string | 必须 | 起点地址 |
| startLat | number | 必须 | 起点纬度 |
| startLng | number | 必须 | 起点经度 |
| endAddress | string | 必须 | 终点地址 |
| endLat | number | 必须 | 终点纬度 |
| endLng | number | 必须 | 终点经度 |
| estDistance | number | 否 | 预估里程（公里，Haversine 距离 × 1.25 绕路系数） |
| estPrice | number | 否 | 预估一口价（起步价 + 里程费 + 加急费） |
| realDistance | number | 否 | 实际里程（公里），结束行程时写入；未结束时为 `null` |
| realPrice | number | 否 | 实际车费（元），结束行程时按实际里程计算；未结束时为 `null` |
| createTime | string | 必须 | 下单时间 |
| scheduledTime | string | 否 | 预约上车时间，非预约单为 `null` |
| driverAcceptTime | string | 否 | 司机接单时间 |
| driverArriveTime | string | 否 | 司机到达上车点时间 |
| pickupTime | string | 否 | 乘客上车 / 开始行程时间 |
| finishTime | string | 否 | 行程结束时间 |
| payTime | string | 否 | 支付完成时间 |

---

### 1.1 乘客创建打车订单

- **接口路径**：`POST /api/orders`
- **请求头 (Headers)**：
  - `Content-Type`: `application/json`
  - `X-User-Id`: `1001`（可选，默认 1001）
- **请求参数说明 (JSON Body - `OrderCreateDTO`)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| startAddress | string | 必须 | 无 | 起点地址，`@NotBlank` |
| startLat | number | 必须 | 无 | 起点纬度，`@DecimalMin(-90.0)` ~ `@DecimalMax(90.0)` |
| startLng | number | 必须 | 无 | 起点经度，`@DecimalMin(-180.0)` ~ `@DecimalMax(180.0)` |
| endAddress | string | 必须 | 无 | 终点地址，`@NotBlank` |
| endLat | number | 必须 | 无 | 终点纬度，`@DecimalMin(-90.0)` ~ `@DecimalMax(90.0)` |
| endLng | number | 必须 | 无 | 终点经度，`@DecimalMin(-180.0)` ~ `@DecimalMax(180.0)` |
| vehicleType | number | 否 | 1 | 车辆类型，`@Min(1)` ~ `@Max(3)`：1-快车，2-优享，3-专车 |
| isReservation | number | 否 | 0 | 是否预约单：0-否，1-是 |
| scheduledTime | string | 条件必填 | 无 | `isReservation = 1` 时必填，格式 `yyyy-MM-ddTHH:mm:ss` |
| isExpedited | number | 否 | 0 | 是否加急：0-否，1-是（加急费 +5 元） |

- **请求样例**：

```json
{
  "startAddress": "华南农业大学五山地铁站A口",
  "startLat": 23.157900,
  "startLng": 113.356800,
  "endAddress": "广州塔地铁站",
  "endLat": 23.106400,
  "endLng": 113.324500,
  "vehicleType": 1,
  "isReservation": 0,
  "isExpedited": 0
}
```

- **响应数据说明 (`Result<OrderVO>`)**：`code` / `message` 见通用约定，`data` 为 `OrderVO`，字段见上方通用返回对象表。
- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {
    "orderId": "2041687352912343041",
    "userId": "1001",
    "driverId": null,
    "vehicleType": 1,
    "isReservation": 0,
    "isExpedited": 0,
    "safetyCode": "4821",
    "orderStatus": 10,
    "orderStatusDesc": "已创建(待接单)",
    "cancelRole": null,
    "cancelReason": null,
    "startAddress": "华南农业大学五山地铁站A口",
    "startLat": 23.157900,
    "startLng": 113.356800,
    "endAddress": "广州塔地铁站",
    "endLat": 23.106400,
    "endLng": 113.324500,
    "estDistance": 7.32,
    "estPrice": 19.37,
    "realDistance": null,
    "realPrice": null,
    "createTime": "2026-12-07T13:30:00",
    "scheduledTime": null,
    "driverAcceptTime": null,
    "finishTime": null
  }
}
```

- **失败响应样例（参数校验不通过）**：

```json
{
  "code": 1,
  "message": "起点地址不能为空",
  "data": null
}
```

- **失败响应样例（预约单未填预约时间）**：

```json
{
  "code": 1,
  "message": "预约单必须填写预约上车时间",
  "data": null
}
```

---

### 1.2 查询订单详情

- **接口路径**：`GET /api/orders/{orderId}`
- **请求头 (Headers)**：`X-User-Id`（可选，默认 1001）
- **路径参数说明**：

| 参数名 | 类型 | 是否必须 | 备注 |
| :--- | :--- | :--- | :--- |
| orderId | number | 必须 | 业务订单号（雪花 ID） |

- **响应数据说明 (`Result<OrderVO>`)**：`data` 为 `OrderVO`。
- **权限规则**：仅下单乘客本人（`userId`）或已接单司机（`driverId`）可查看，其他用户抛「无权查看该订单」。
- **成功响应样例**：同 1.1 的 `data` 结构。
- **失败响应样例（订单不存在）**：

```json
{
  "code": 1,
  "message": "订单不存在: 9999999999999999999",
  "data": null
}
```

- **失败响应样例（无权查看）**：

```json
{
  "code": 1,
  "message": "无权查看该订单",
  "data": null
}
```

---

### 1.3 查询当前用户的订单列表（分页）

- **接口路径**：`GET /api/orders`
- **请求头 (Headers)**：`X-User-Id`（可选，默认 1001）
- **查询参数说明 (Query Params)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| orderStatus | number | 否 | 无 | 按订单状态码过滤，不传则查全部状态 |
| pageNum | number | 否 | 1 | 页码，从 1 开始 |
| pageSize | number | 否 | 10 | 每页条数 |

- **响应数据说明 (`Result<PageResult<OrderVO>>`)**：

| 字段名 | 类型 | 是否必须 | 备注 |
| :--- | :--- | :--- | :--- |
| code | number | 必须 | 响应状态码：0-成功 |
| message | string | 必须 | 提示信息 |
| data | object | 必须 | 分页对象，结构见下 |
| data.total | number | 必须 | 符合条件的总记录数 |
| data.records | array | 必须 | 当前页订单列表，元素结构同 `OrderVO`，按 `createTime` 倒序 |

- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {
    "total": 2,
    "records": [
      {
        "orderId": "2041687352912343041",
        "userId": "1001",
        "driverId": null,
        "vehicleType": 1,
        "isReservation": 0,
        "isExpedited": 0,
        "safetyCode": "4821",
        "orderStatus": 10,
        "orderStatusDesc": "已创建(待接单)",
        "cancelRole": null,
        "cancelReason": null,
        "startAddress": "华南农业大学五山地铁站A口",
        "startLat": 23.157900,
        "startLng": 113.356800,
        "endAddress": "广州塔地铁站",
        "endLat": 23.106400,
        "endLng": 113.324500,
        "estDistance": 7.32,
        "estPrice": 19.37,
        "realDistance": null,
        "realPrice": null,
        "createTime": "2026-12-07T13:30:00",
        "scheduledTime": null,
        "driverAcceptTime": null,
        "finishTime": null
      }
    ]
  }
}
```

---

### 1.4 乘客取消订单

- **接口路径**：`POST /api/orders/{orderId}/cancel`
- **请求头 (Headers)**：
  - `Content-Type`: `application/json`（携带 Body 时）
  - `X-User-Id`: `1001`（可选，默认 1001）
- **路径参数说明**：

| 参数名 | 类型 | 是否必须 | 备注 |
| :--- | :--- | :--- | :--- |
| orderId | number | 必须 | 业务订单号（雪花 ID） |

- **请求参数说明 (JSON Body - `OrderCancelDTO`，可省略)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| cancelReason | string | 否 | 「乘客主动取消」 | 最长 255 字符（`@Size(max = 255)`）；留空时由服务端填默认值 |

- **请求样例**：

```json
{
  "cancelReason": "临时有事不需要用车了"
}
```

- **业务规则**：
  - 仅订单创建者本人可取消。
  - 仅订单状态为 `10`（已创建）或 `20`（司机已接单）时允许取消。
  - 更新采用「带状态条件更新」，若并发下状态已变更，返回「订单状态已变更，取消失败，请刷新重试」。
  - 取消成功后 `orderStatus = 90`、`cancelRole = 1`（乘客取消）。

- **响应数据说明 (`Result<OrderVO>`)**：`data` 为取消后的最新 `OrderVO`。
- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {
    "orderId": "2041687352912343041",
    "userId": "1001",
    "orderStatus": 90,
    "orderStatusDesc": "已取消",
    "cancelRole": 1,
    "cancelReason": "临时有事不需要用车了"
  }
}
```

> 注：上例为精简展示，实际 `data` 包含 `OrderVO` 的全部字段。

- **失败响应样例（状态不允许取消）**：

```json
{
  "code": 1,
  "message": "当前订单状态不允许取消",
  "data": null
}
```

- **失败响应样例（非本人取消）**：

```json
{
  "code": 1,
  "message": "只能取消自己发起的订单",
  "data": null
}
```

---

### 1.5 查询当前待抢订单池（司机端）

- **接口路径**：`GET /api/orders/pool`
- **请求头 (Headers)**：`X-User-Id`（可选，默认 1001；司机调试时传 `2001` 等司机 ID）
- **请求参数**：无
- **响应数据说明 (`Result<List<OrderVO>>`)**：`data` 为订单数组，元素结构同 `OrderVO`，按 `createTime` 倒序。
- **业务规则**：
  - 乘客调用 `POST /api/orders` 下单成功后，订单会同步写入 Redis 待抢池：Hash `rp:order:pool:{orderId}`（含 `status=10`、`userId`、`driverId`）TTL 为 **1800 秒（30 分钟）**，同时将订单号加入 Set `rp:order:pool:ids`。
  - 本接口先从 Set 读取订单 ID，再到 MySQL 查询并过滤 `orderStatus = 10`，因此 Redis 中过期残留的 ID 不会出现在结果中。
  - 乘客取消订单（`POST /api/orders/{orderId}/cancel`）成功后，会同步删除该 Hash 与 Set 成员，避免司机抢到已取消订单。

- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": [
    {
      "orderId": "2041687352912343041",
      "userId": "1001",
      "driverId": null,
      "vehicleType": 1,
      "isReservation": 0,
      "isExpedited": 0,
      "safetyCode": "4821",
      "orderStatus": 10,
      "orderStatusDesc": "已创建(待接单)",
      "cancelRole": null,
      "cancelReason": null,
      "startAddress": "华南农业大学五山地铁站A口",
      "startLat": 23.157900,
      "startLng": 113.356800,
      "endAddress": "广州塔地铁站",
      "endLat": 23.106400,
      "endLng": 113.324500,
      "estDistance": 7.32,
      "estPrice": 19.37,
      "realDistance": null,
      "realPrice": null,
      "createTime": "2026-12-07T17:30:00",
      "scheduledTime": null,
      "driverAcceptTime": null,
      "finishTime": null
    }
  ]
}
```

- **空池响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": []
}
```

---

### 1.6 司机原子抢单（Redis Lua）

- **接口路径**：`POST /api/orders/{orderId}/grab`
- **请求头 (Headers)**：`X-User-Id`（司机 ID，如 `2001`；不传默认 `1001`）
- **路径参数说明**：

| 参数名 | 类型 | 是否必须 | 备注 |
| :--- | :--- | :--- | :--- |
| orderId | number | 必须 | 业务订单号（雪花 ID） |

- **请求参数**：无请求体。
- **响应数据说明 (`Result<OrderVO>`)**：`data` 为抢单成功后的最新 `OrderVO`（`orderStatus = 20` 且 `driverId` 为当前司机）。

- **Lua 脚本原子性说明**：
  - Redis 将 `resources/lua/grab_order.lua` 作为**一条命令原子执行**，脚本内依次完成「订单是否存在 → 状态是否仍为 `10` → 是否乘客本人 → `HSET status=20, driverId` → `SREM` 移出待抢池」。
  - 多个司机并发抢同一单时，**有且仅有一个请求返回 `code: 0`**，其余请求直接在 Redis 层被拦截，不会造成 MySQL 超抢。
  - Lua 执行成功后，服务端再以 `orderId + orderStatus = 10` 为条件回写 MySQL（更新 `driverId`、`orderStatus = 20`、`driverAcceptTime`）；若 MySQL 条件更新失败，返回「订单状态异常，抢单落库失败」。

- **Lua 返回值与异常处理**：

| Lua 返回值 | 含义 | 接口响应 message |
| :--- | :--- | :--- |
| `1` | 抢单成功 | `操作成功` |
| `0` | 订单已被其他司机抢走 / 状态非待接单 | `手慢了，该订单已被其他司机抢走` |
| `-1` | 订单不在池中（已过期或被取消） | `订单不存在或已超时失效` |
| `-2` | 乘客抢自己发布的订单 | `不能抢自己发布的订单` |

- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {
    "orderId": "2041687352912343041",
    "userId": "1001",
    "driverId": "2001",
    "vehicleType": 1,
    "isReservation": 0,
    "isExpedited": 0,
    "safetyCode": "4821",
    "orderStatus": 20,
    "orderStatusDesc": "司机已接单",
    "cancelRole": null,
    "cancelReason": null,
    "startAddress": "华南农业大学五山地铁站A口",
    "startLat": 23.157900,
    "startLng": 113.356800,
    "endAddress": "广州塔地铁站",
    "endLat": 23.106400,
    "endLng": 113.324500,
    "estDistance": 7.32,
    "estPrice": 19.37,
    "realDistance": null,
    "realPrice": null,
    "createTime": "2026-12-07T17:30:00",
    "scheduledTime": null,
    "driverAcceptTime": "2026-12-07T17:31:12",
    "finishTime": null
  }
}
```

- **失败响应样例（被其他司机抢先）**：

```json
{
  "code": 1,
  "message": "手慢了，该订单已被其他司机抢走",
  "data": null
}
```

- **失败响应样例（订单超时失效）**：

```json
{
  "code": 1,
  "message": "订单不存在或已超时失效",
  "data": null
}
```

- **失败响应样例（乘客抢自己的单）**：

```json
{
  "code": 1,
  "message": "不能抢自己发布的订单",
  "data": null
}
```

---

### 1.7 预估打车里程与价格

- **接口路径**：`POST /api/orders/estimate`
- **请求头 (Headers)**：`Content-Type: application/json`；`X-User-Id` 可选（任意用户）
- **请求参数说明 (JSON Body - `PriceEstimateDTO`)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| startLat | number | 必须 | 无 | 起点纬度，`-90.0` ~ `90.0` |
| startLng | number | 必须 | 无 | 起点经度，`-180.0` ~ `180.0` |
| endLat | number | 必须 | 无 | 终点纬度，`-90.0` ~ `90.0` |
| endLng | number | 必须 | 无 | 终点经度，`-180.0` ~ `180.0` |
| vehicleType | number | 否 | 1 | 车辆类型：1-快车，2-优享，3-专车 |
| isExpedited | number | 否 | 0 | 是否加急：0-否，1-是 |

- **请求样例**：

```json
{
  "startLat": 23.157900,
  "startLng": 113.356800,
  "endLat": 23.106400,
  "endLng": 113.324500,
  "vehicleType": 1,
  "isExpedited": 0
}
```

- **响应数据说明 (`Result<PriceEstimateVO>`)**：

| 字段名 | 类型 | 备注 |
| :--- | :--- | :--- |
| estDistance | number | 预估里程（公里） |
| estPrice | number | 预估一口价（元） |
| vehicleType | number | 车辆类型 |
| isExpedited | number | 是否加急 |

- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {
    "estDistance": 7.32,
    "estPrice": 19.37,
    "vehicleType": 1,
    "isExpedited": 0
  }
}
```

---

### 1.8 司机查询当前进行中的订单

- **接口路径**：`GET /api/orders/driver/current`
- **请求头 (Headers)**：`X-User-Id`（**司机 ID，如 `2001`**）
- **请求参数**：无
- **业务规则**：查询 `driverId` 为当前司机且状态为 `20`（已接单）、`30`（已到达）、`40`（行程中）的订单，按 `driverAcceptTime` 倒序取最新 1 条；无进行中订单时 `data` 为 `null`。
- **响应数据说明 (`Result<OrderVO>`)**：`data` 为 `OrderVO` 或 `null`。
- **成功响应样例（有进行中订单）**：同 1.1 的 `data` 结构，`orderStatus` 为 `20/30/40` 之一。
- **成功响应样例（无订单）**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": null
}
```

---

### 1.9 司机到达上车点（20 → 30）

- **接口路径**：`POST /api/orders/{orderId}/arrive`
- **请求头 (Headers)**：`X-User-Id`（**司机 ID，如 `2001`**）
- **路径参数**：`orderId`（必须，业务订单号）
- **请求参数**：无请求体。
- **业务规则**：仅该订单接单司机可操作；订单状态必须为 `20`（已接单）；带 `orderId + driverId + status=20` 条件更新为 `30`，写入 `driverArriveTime`；成功后执行订单详情缓存双删。
- **成功响应样例**：`Result<OrderVO>`，`orderStatus = 30`、`orderStatusDesc = "司机已到达"`、`driverArriveTime` 有值。
- **失败响应样例**：

```json
{
  "code": 1,
  "message": "当前订单状态不是已接单，无法确认到达",
  "data": null
}
```

---

### 1.10 司机核销安全码开始行程（30 → 40）

- **接口路径**：`POST /api/orders/{orderId}/start`
- **请求头 (Headers)**：`Content-Type: application/json`；`X-User-Id`（**司机 ID，如 `2001`**）
- **路径参数**：`orderId`（必须）
- **请求参数说明 (JSON Body - `OrderStartDTO`)**：

| 参数名 | 类型 | 是否必须 | 校验规则与备注 |
| :--- | :--- | :--- | :--- |
| safetyCode | string | 必须 | 4 位数字，正则 `^\d{4}$`；需与下单时生成的安全码一致 |

- **请求样例**：

```json
{
  "safetyCode": "5808"
}
```

- **业务规则**：仅接单司机可操作；状态必须为 `30`（已到达）；安全码校验通过后带条件更新为 `40`（行程中），写入 `pickupTime`；成功后双删缓存。
- **成功响应样例**：`Result<OrderVO>`，`orderStatus = 40`、`orderStatusDesc = "行程中"`、`pickupTime` 有值。
- **失败响应样例**：

```json
{
  "code": 1,
  "message": "安全码错误，请核对乘客提供的4位数字",
  "data": null
}
```

---

### 1.11 司机结束行程待支付（40 → 50）

- **接口路径**：`POST /api/orders/{orderId}/finish`
- **请求头 (Headers)**：`Content-Type: application/json`（携带 Body 时）；`X-User-Id`（**司机 ID，如 `2001`**）
- **路径参数**：`orderId`（必须）
- **请求参数说明 (JSON Body - `OrderFinishDTO`，可省略)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| realDistance | number | 否 | 预估里程 | 实际行驶里程（公里），最小 `0.1`，保留 3 位小数 |

- **请求样例**：

```json
{
  "realDistance": 8.50
}
```

- **业务规则**：仅接单司机可操作；状态必须为 `40`（行程中）；`realPrice` 按实际里程重算（起步价 + 里程费 + 加急费）；带条件更新为 `50`（已完成待支付），写入 `finishTime`、`realDistance`、`realPrice`；成功后双删缓存。Body 传 `{}` 或不传则默认按预估里程结算。
- **成功响应样例**：`Result<OrderVO>`，`orderStatus = 50`、`orderStatusDesc = "已完成待支付"`、`finishTime` / `realDistance` / `realPrice` 有值。
- **失败响应样例**：

```json
{
  "code": 1,
  "message": "只有行程中的订单才能结束",
  "data": null
}
```

---

### 1.12 乘客模拟支付订单（50 → 60）

- **接口路径**：`POST /api/orders/{orderId}/pay`
- **请求头 (Headers)**：`X-User-Id`（可选，**须为下单乘客本人**，默认 1001）
- **路径参数**：`orderId`（必须）
- **请求参数**：无请求体。
- **业务规则**：仅下单乘客本人可支付；状态必须为 `50`（待支付）；带 `orderId + userId + status=50` 条件更新为 `60`（已支付），写入 `payTime`；成功后双删缓存。
- **成功响应样例**：`Result<OrderVO>`，`orderStatus = 60`、`orderStatusDesc = "已支付"`、`payTime` 有值。
- **失败响应样例**：

```json
{
  "code": 1,
  "message": "当前订单状态不是待支付",
  "data": null
}
```

---

## 2. 司机定位与附近检索模块接口 (DriverLocation)

> **模块基础路径**：`/api/drivers`
> **全局响应结构**：所有接口统一返回 `Result<T>` 包装结构。
> **核心机制（成员级 TTL 心跳 + 惰性清理）**：Redis GEO 是整体 ZSet，无法对单个司机设置过期时间，因此每次上报位置除 `GEOADD rp:driver:geo 经度 纬度 司机ID` 外，还会写入独立心跳 Key `SET rp:driver:hb:{driverId} 1 EX 60`（TTL 由 `RedisConstants.DRIVER_HEARTBEAT_TTL_SECONDS` 控制，当前 **60 秒**）。查询附近司机时先批量 `MGET` 心跳，过滤掉心跳已过期的「僵尸司机」，并顺手将其从 GEO 池中移除。
> **司机身份**：由 `X-User-Id` 请求头指定（调试时传 `2001`、`2002` 等；不传默认 `1001`）。

### 通用返回对象 `NearbyDriverVO`

| 字段名 | 类型 | 是否必须 | 备注 |
| :--- | :--- | :--- | :--- |
| driverId | number | 必须 | 司机 ID |
| distanceKm | number | 必须 | 距查询点的球面距离（公里），保留 2 位小数 |
| lng | number | 必须 | 司机当前经度 |
| lat | number | 必须 | 司机当前纬度 |

---

### 2.1 司机上线 / 上报实时位置

- **接口路径**：`POST /api/drivers/location`
- **请求头 (Headers)**：
  - `Content-Type`: `application/json`
  - `X-User-Id`: `2001`（司机 ID；不传默认 `1001`）
- **请求参数说明 (JSON Body - `DriverLocationDTO`)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| lng | number | 必须 | 无 | 当前经度，`@DecimalMin(-180.0)` ~ `@DecimalMax(180.0)` |
| lat | number | 必须 | 无 | 当前纬度，`@DecimalMin(-90.0)` ~ `@DecimalMax(90.0)` |

- **请求样例**：

```json
{
  "lng": 113.358000,
  "lat": 23.159000
}
```

- **响应数据说明 (`Result<Void>`)**：`data` 固定为 `null`。
- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": null
}
```

- **失败响应样例（参数校验不通过）**：

```json
{
  "code": 1,
  "message": "经度范围不正确",
  "data": null
}
```

---

### 2.2 司机主动下线

- **接口路径**：`POST /api/drivers/offline`
- **请求头 (Headers)**：`X-User-Id`（司机 ID，如 `2001`）
- **请求参数**：无请求体。
- **副作用**：
  - 从 `rp:driver:geo` 中移除该司机成员；
  - 删除心跳 Key `rp:driver:hb:{driverId}`。
- **响应数据说明 (`Result<Void>`)**：`data` 固定为 `null`。
- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": null
}
```

---

### 2.3 查询附近在线司机

- **接口路径**：`GET /api/drivers/nearby`
- **请求头 (Headers)**：`X-User-Id`（可选，任意用户均可查询）
- **查询参数说明 (Query Params)**：

| 参数名 | 类型 | 是否必须 | 默认值 | 校验规则与备注 |
| :--- | :--- | :--- | :--- | :--- |
| lng | number | 必须 | 无 | 查询中心点经度 |
| lat | number | 必须 | 无 | 查询中心点纬度 |
| radiusKm | number | 否 | 5.0 | 搜索半径（公里） |
| limit | number | 否 | 10 | 最多返回司机数量 |

- **响应数据说明 (`Result<List<NearbyDriverVO>>`)**：`data` 为在线司机数组，按距离**从近到远**排序，元素结构见 `NearbyDriverVO` 字段表。
- **业务规则**：
  - 内部先按 `limit × 2` 取候选，避免因部分司机心跳刚过期导致有效司机不足。
  - 一次 `MGET` 批量查询所有候选司机的心跳 Key；心跳缺失（已过期）的司机不返回，并从 GEO 池惰性清理。
  - 距离保留 2 位小数。

- **请求样例**：

```text
GET /api/drivers/nearby?lng=113.3568&lat=23.1579&radiusKm=5&limit=10
```

- **成功响应样例**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": [
    {
      "driverId": 2001,
      "distanceKm": 0.17,
      "lng": 113.358,
      "lat": 23.159
    },
    {
      "driverId": 2002,
      "distanceKm": 0.95,
      "lng": 113.365,
      "lat": 23.162
    }
  ]
}
```

- **空 result 样例（附近无在线司机）**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": []
}
```

---

## 3. 测试与鉴权探针接口 (Test)

> **模块基础路径**：`/api/test`
> **用途**：开发期验证 `MockAuthInterceptor` 是否正确把 `X-User-Id` 写入 `UserContext`。接入真实 JWT 后可移除或改为返回脱敏用户信息。

### 3.1 获取当前请求的用户 ID

- **接口路径**：`GET /api/test`
- **请求头 (Headers)**：`X-User-Id`（可选，如 `2001`；不传默认 `1001`）
- **请求参数**：无
- **响应数据说明 (`Result<Long>`)**：`data` 为当前请求上下文中的用户 ID（数字）。
- **成功响应样例（传 `X-User-Id: 2001`）**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": 2001
}
```

- **成功响应样例（不传请求头）**：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": 1001
}
```

---

## 附录：预估费用计算规则（当前版本）

- 预估里程：`Haversine(起点, 终点) × 1.25`（绕路系数），最小 `0.5` 公里，保留 2 位小数。
- 预估一口价：起步价（3 公里内）+ 超出里程 × 每公里单价 + 加急费。

| 车辆类型 | 起步价（元） | 超出部分单价（元/公里） |
| :--- | :--- | :--- |
| 1-快车 | 10 | 2.4 |
| 2-优享 | 15 | 3.2 |
| 3-专车 | 22 | 4.5 |

- 加急订单（`isExpedited = 1`）额外加收 5 元。
- 该口价为本地估算，接入高德/腾讯地图路径规划后可替换为真实道路里程计费。
