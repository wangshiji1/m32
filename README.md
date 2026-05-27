# TSDB Gateway - 时序数据统一查询网关

## 项目简介

TSDB Gateway 是一个基于 Java 开发的时序数据统一查询网关，兼容 InfluxDB、TimescaleDB、Prometheus 三类时序数据库，提供统一的查询语法和 REST API 接口。

## 核心特性

- **统一查询语法**: 提供类 SQL 的统一查询语法，屏蔽底层数据库差异
- **自动路由**: 根据查询自动路由到对应的数据源
- **跨库聚合**: 支持跨多个时序库的聚合同一指标
- **降采样**: 支持按时间间隔对数据进行降采样聚合
- **分页与过滤**: 支持分页查询和多条件过滤
- **Redis 缓存**: 热点查询结果缓存到 Redis，提升查询性能
- **权限校验**: JWT 认证 + 基于角色的权限控制

## 模块架构

```
tsdb-gateway/
├── tsdb-common/              # 公共模块（实体类、DTO、工具类）
├── tsdb-sql-parser/          # SQL 解析模块（统一查询语法解析）
├── tsdb-protocol-adapter/    # 协议适配模块（InfluxDB、TimescaleDB、Prometheus）
├── tsdb-query-router/        # 查询路由模块
├── tsdb-result-merger/       # 结果合并模块（跨库聚合、降采样）
├── tsdb-auth/                # 权限校验模块（JWT认证、权限控制）
├── tsdb-cache/               # 缓存模块（Redis 缓存）
└── tsdb-gateway-core/        # 核心网关模块（REST API 入口）
```

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.8+
- Redis 6.0+ (可选，用于缓存)

### 构建项目

```bash
mvn clean package -DskipTests
```

### 启动网关

```bash
java -jar tsdb-gateway-core/target/tsdb-gateway-core-1.0.0.jar [port]
```

默认端口为 8080。

### 默认账户

| 用户名 | 密码 | 角色 |
|--------|------|------|
| admin  | admin | admin |
| viewer | viewer | viewer |

## 统一查询语法

### 基本语法

```sql
SELECT <fields|aggregation>
FROM <metric>
WHERE <conditions>
[GROUP BY time(<interval>)]
[ORDER BY <field> [ASC|DESC]]
[LIMIT <limit>]
[OFFSET <offset>]
[SOURCE(<datasource1>, <datasource2>, ...)]
[CACHE <TRUE|FALSE|ttl_seconds>]
```

### 查询示例

1. **查询所有字段**
   ```sql
   SELECT * FROM cpu_usage WHERE time >= now() - 1h
   ```

2. **查询指定字段**
   ```sql
   SELECT usage, count FROM cpu_usage WHERE time >= now() - 1h
   ```

3. **带标签过滤**
   ```sql
   SELECT usage FROM cpu_usage WHERE host = 'server-01' AND time >= now() - 15m
   ```

4. **聚合查询**
   ```sql
   SELECT AVG(usage) FROM cpu_usage WHERE time >= now() - 1h
   ```

5. **降采样查询**
   ```sql
   SELECT AVG(usage) FROM cpu_usage WHERE time >= now() - 1h GROUP BY time(5m)
   ```

6. **分页查询**
   ```sql
   SELECT * FROM metric_name WHERE time >= now() - 1h LIMIT 100 OFFSET 0
   ```

7. **指定数据源**
   ```sql
   SELECT * FROM metric_name WHERE time >= now() - 1h SOURCE(influxdb)
   ```

8. **多数据源查询**
   ```sql
   SELECT * FROM metric_name WHERE time >= now() - 1h SOURCE(influxdb, prometheus)
   ```

9. **禁用缓存**
   ```sql
   SELECT * FROM metric_name WHERE time >= now() - 1h CACHE FALSE
   ```

### 支持的聚合函数

| 函数 | 说明 |
|------|------|
| COUNT | 计数 |
| SUM | 求和 |
| AVG | 平均值 |
| MIN | 最小值 |
| MAX | 最大值 |
| FIRST | 第一个值 |
| LAST | 最后一个值 |
| MEDIAN | 中位数 |

### 时间格式

- 相对时间: `now() - 1h`、`now() - 15m`、`now() - 1d`
- 绝对时间: 毫秒时间戳，如 `1700000000000`
- ISO 格式: `2023-11-14T10:00:00Z`

### 支持的数据源类型

| 类型 | 代码 | 说明 |
|------|------|------|
| InfluxDB | influxdb | InfluxDB 时序数据库 |
| TimescaleDB | timescaledb | TimescaleDB (PostgreSQL 扩展) |
| Prometheus | prometheus | Prometheus 监控系统 |

## REST API

### 1. 查询接口

**POST /api/query**

请求体:
```json
{
  "metric": "cpu_usage",
  "fields": ["usage"],
  "tags": {"host": "server-01"},
  "timeRange": {"relativeStart": "-1h"},
  "aggregation": "AVG",
  "aggregationField": "usage",
  "downsampling": {"interval": "5m", "aggregationFunction": "avg"},
  "pagination": {"offset": 0, "limit": 100},
  "useCache": true,
  "cacheTimeoutSeconds": 300
}
```

**GET /api/query?q=<query_string>**

### 2. 数据源管理

**GET /api/datasources** - 获取所有数据源

**POST /api/datasources** - 添加数据源

**DELETE /api/datasources/{id}** - 删除数据源

**POST /api/datasources/test** - 测试数据源连接

### 3. 认证接口

**POST /api/auth/login** - 用户登录

请求体:
```json
{
  "username": "admin",
  "password": "admin"
}
```

**POST /api/auth/verify** - 验证 Token

### 4. 缓存管理

**GET /api/cache/stats** - 获取缓存统计

**POST /api/cache/invalidate?key=<key>** - 失效指定缓存

**POST /api/cache/invalidate/metric?metric=<name>** - 失效指定指标的缓存

**POST /api/cache/invalidate/all** - 失效所有缓存

### 5. 健康检查

**GET /api/health** - 健康检查

**GET /api/info** - 获取网关信息

## 配置说明

### 数据源配置

```json
{
  "id": "influxdb-01",
  "name": "InfluxDB-Server1",
  "type": "INFLUXDB",
  "host": "localhost",
  "port": 8086,
  "database": "telegraf",
  "username": "admin",
  "password": "admin",
  "timeoutMs": 5000,
  "enabled": true
}
```

### 时间单位

| 单位 | 说明 |
|------|------|
| ms | 毫秒 |
| s | 秒 |
| m | 分钟 |
| h | 小时 |
| d | 天 |
| w | 周 |

## 架构设计

### 查询流程

1. 接收查询请求 (SQL 字符串或 JSON 对象)
2. SQL 解析器解析统一查询语法
3. 权限校验 (JWT 认证 + 权限检查)
4. 缓存检查 (如启用缓存，先查询 Redis)
5. 查询路由 (根据数据源类型分发查询)
6. 协议适配 (转换为对应数据库的查询语言)
7. 执行查询 (并发执行多个数据源查询)
8. 结果合并 (聚合、降采样、分页)
9. 缓存存储 (如启用缓存，存储结果)
10. 返回统一格式的查询结果

### 权限模型

- **admin**: 完全访问权限
- **editor**: 查询、数据源管理权限
- **viewer**: 查询权限

## 技术栈

- Java 17
- Maven 多模块
- JWT (jjwt)
- Redis (Jedis)
- SLF4J + Logback
- Jackson JSON
- Apache Commons Lang3
- Guava

## License

MIT License
