# 轻量 WMS 仓储管理系统

面向仓储业务的 Spring Boot 3 后端：仓库/库位/物料、入库/出库单据、库存台账与流水，重点实现 **Seata AT 跨库全局事务**、**Spring AOP 幂等/操作日志**、**CXF WebService**，并用 **Arthas** 做过接口 trace 分析。

详细项目介绍、业务流程和关键代码见：[docs/WMS项目介绍与关键点.md](docs/WMS项目介绍与关键点.md)。

## 技术栈

- Java 17 / Spring Boot 3.2.5 / Spring MVC
- MyBatis-Plus 3.5.5 / MySQL 8.0
- Redis（幂等键）
- Seata 2.7.0（AT 模式）
- Spring AOP
- Apache CXF 4.2.1（JAX-WS / SOAP）
- Knife4j 4.4.0（OpenAPI 文档）
- Maven / PowerShell 5.1 冒烟测试脚本

## 已实现功能

| 模块 | 功能 |
| --- | --- |
| 基础资料 | 仓库、库位、物料的增删改查与分页筛选；物料安全库存字段 |
| 入库 | 新建入库单、分页/详情、审核入库（增加库存 + 写库存流水）、草稿作废 |
| 出库 | 新建出库单、分页/详情、审核出库（条件扣减库存 + 写流水）、草稿作废 |
| 库存 | 库存分页查询、流水分页查询、低于安全库存的预警列表 |
| 幂等/日志 | `@Idempotent`（Redis SETNX）与 `@OperationLog` 两个 AOP 切面；操作日志落库 |
| SOAP | `MaterialWebService`：`syncMaterial` / `listMaterials`，WSDL 可访问 |
| 测试 | `scripts/smoke-test.ps1` 自动化冒烟测试，当前 23 项检查全部通过 |

规模：**10 张业务表**（单据/基础资料库 8 张，库存库 2 张，另各库有 Seata `undo_log`）；**25 个 REST 接口** + **2 个 SOAP 操作**；**2 个 AOP 切面**。

## 架构与关键设计

```text
 HTTP/JSON（Postman / 脚本）
        │
 wms-doc 库（单据/基础资料/操作日志）   ◄── Seata TC（8091，2.7.0）──►   wms-inventory 库（库存/流水）
        │                                                                      │
        └────────────────── 同一应用内两个数据源（DataSourceProxy） ─────────────┘

 模拟 ERP ──SOAP/CXF──► /ws/material?wsdl
```

- 这是一个**单应用 + 双数据源**的实现：`wms_doc` 与 `wms_inventory` 分开，通过 Seata AT 协调跨库事务。没有拆成两个微服务，XID 在同一 JVM 内传播；因此简历里应写“跨库全局事务”，不要写“跨服务”。
- 两个数据源都手动包装为 Seata `DataSourceProxy`，并在配置中关闭自动代理（`seata.enable-auto-data-source-proxy: false`），避免重复代理。
- `SeataSpringFenceAutoConfiguration` 被显式排除：fence 是 TCC 场景用到的自动配置，本项目使用 AT，不需要它；排除后避免了“多个 DataSource 找不到唯一 Bean”的启动错误。
- 审核入库/出库入口使用 `@GlobalTransactional`。两个本地事务通过 `TransactionTemplate` 分别在 `wms_doc`、`wms_inventory` 上执行；库存操作失败时 Seata 回滚已完成的分支。

### 库存并发与回滚

- 出库扣减用条件更新：

```sql
UPDATE wms_inventory
SET quantity = quantity - #{qty}
WHERE warehouse_id = #{warehouseId}
  AND location_id  = #{locationId}
  AND material_id  = #{materialId}
  AND batch_no     = #{batchNo}
  AND quantity >= #{qty};
```

  更新行数为 0 → 抛“库存不足”，整单失败。入库采用唯一键 + 先 UPDATE 后 INSERT 的方式累加库存。
- 已验证的 Seata 回滚场景：出库单第 1 个物料库存充足、第 2 个物料库存不足 → 接口返回 400；出库单回到 `0 草稿`，第 1 个物料的库存不变，且该单没有库存流水。冒烟脚本中包含该断言。
- 幂等：`@Idempotent(prefix="wms:inbound:audit", key="#id")` / 出库同理，Redis SETNX 命中时返回 409；业务异常时删除 Redis 键，修复后可以重试。重复审核不重复加库存。
- 操作日志：`@OperationLog` 切面写入 `wms_operation_log`（操作人来自请求头 `X-Operator`，记录方法、动作、耗时）；写日志失败只降级为应用日志，不影响业务。

### SOAP

- 接口：`POST /ws/material`，WSDL：`http://localhost:8081/ws/material?wsdl`
- 已通过原始 SOAP 请求验证 `syncMaterial` 和 `listMaterials`（脚本中有对应 XML）。
- 使用 Jakarta JAX-WS 注解（Boot 3 环境），不要使用 `javax.jws`。

## 快速启动

前置：Java 17+、Maven 3.8+、MySQL 8、Redis、Seata Server 2.7.0。

```powershell
# 1) 初始化两个库（幂等，可重复执行；演示数据用 INSERT IGNORE）
mysql -uroot -p123456 --default-character-set=utf8mb4 < sql/init.sql

# 2) 启动 Seata TC（默认端口 8091）
#    用 Apache Seata 2.7.0 发行包：
#    seata-server\bin\seata-server.bat   （或 Linux 下 seata-server.sh）
#    本工作区已有： ..\..\tools\seata\apache-seata-2.7.0-incubating-bin\seata-server

# 3) 启动应用（数据库/Redis 连接见 src/main/resources/application.yml，可按本机修改）
mvn spring-boot:run
# 或： mvn clean package -DskipTests; java -jar target\wms-1.0.0.jar
```

启动后：

- Knife4j：<http://localhost:8081/doc.html>
- 物料 WSDL：<http://localhost:8081/ws/material?wsdl>
- OpenAPI：<http://localhost:8081/v3/api-docs>（已导出到 `docs/openapi.json`，可直接导入 Postman）
- 冒烟测试：`powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1`

> 本机验证环境：JDK 21（编译目标 17）、MySQL 8（root/123456）、Redis 6379、Seata 2.7.0 TC 8091；验证日期 2026-12-16。

## API 概要

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET/POST/PUT/DELETE | `/api/warehouses`（及 `/{id}`） | 仓库 CRUD |
| GET/POST/PUT/DELETE | `/api/locations`（及 `/{id}`） | 库位 CRUD，`warehouseId` 筛选 |
| GET/POST/PUT/DELETE | `/api/materials`（及 `/{id}`） | 物料 CRUD，`keyword` 筛选 |
| POST | `/api/inbound-orders` | 新建入库单（草稿） |
| GET | `/api/inbound-orders` | 入库单分页（`warehouseId/status/keyword`） |
| GET | `/api/inbound-orders/{id}` | 入库单与明细 |
| POST | `/api/inbound-orders/{id}/audit` | 审核入库（Seata 全局事务 + 幂等） |
| POST | `/api/inbound-orders/{id}/cancel` | 作废草稿 |
| 同上 | `/api/outbound-orders/...` | 出库单流程 |
| GET | `/api/inventory` | 库存分页 |
| GET | `/api/inventory/transactions` | 流水分页 |
| GET | `/api/inventory/alerts` | 安全库存预警 |
| SOAP | `/ws/material?wsdl` | 物料同步/查询 |

请求头 `X-Operator` 用于记录操作人；本项目没有实现登录鉴权，演示而已。

## 数据库

`wms_doc`：`wms_warehouse`、`wms_location`、`wms_material`、`wms_inbound_order`、`wms_inbound_item`、`wms_outbound_order`、`wms_outbound_item`、`wms_operation_log`、`undo_log`；
`wms_inventory`：`wms_inventory`、`wms_inventory_txn`、`undo_log`。

初始数据：2 个仓库、3 个库位、3 个物料、3 条库存；可以按 `sql/init.sql` 查看。

## 验证记录（2026-12-16）

- 冒烟测试：**23/23 PASS**（基础资料、入库审核、幂等、出库、Seata 回滚、SOAP、库存/流水/预警）。
- Seata 回滚断言：库存不足时 出库单状态=0、原库存不变、失败单无流水；再次审核仍返回业务错误（幂等键已释放）。
- 幂等断言：重复审核同一单返回 409，库存不再变化。
- SOAP：`syncMaterial` 返回 `OK:<code>`，`listMaterials` 能查到新同步的物料。
- Arthas 4.3.6 trace 证据保存在 `docs/arthas-wms-audit-trace.txt`：`InboundService.audit` 代理耗时约 **122.96 ms**，方法体约 **61.57 ms**，其中两个 TransactionTemplate 分支约 **17.62 ms / 33.37 ms**。这次 trace 定位到耗时集中在本地事务分支，而不是业务校验。

## 已知限制

- 只有后端，没有前端页面。
- Seata 采用单应用双数据源，不是两个独立微服务；TC 使用 file store，适合学习和演示。
- 没有登录/RBAC，操作人由 `X-Operator` 传入；正式环境需要接入认证与审计。
- 盘点、库存锁定等为可选扩展，当前未实现。
- 库存预警跨库查询是在内存中过滤（演示规模）；生产可改为定时任务或宽表。
- 测试是 PowerShell 冒烟脚本（模拟真实 HTTP/SOAP 调用），不是 JUnit 单元测试。

## 简历写法（已验证事实）

```text
轻量 WMS 仓储管理系统 | 后端开发（独立完成） | 2026.12
技术栈：Spring Boot 3.2.5 / Java 17 / MyBatis-Plus / MySQL 8 / Redis / Seata / Spring AOP / Apache CXF

- 独立完成仓库、库位、物料、入库/出库单据与库存台账模块，设计 10 张业务表、25 个 REST 接口；
- 采用唯一约束 + 条件更新原子扣减库存并记录库存流水，库存不足时整单失败，避免并发超卖；
- 基于 Seata AT 协调单据库与库存库的跨库事务，验证库存不足场景下单据状态与库存同步回滚；
- 通过 Spring AOP + Redis 实现审核幂等与操作日志（重复审核返回 409），使用 CXF 发布物料 WebService 接口，并用 Arthas trace 分析审核接口耗时。
```

## 可继续改进

- 拆分为两个 Spring Boot 服务（单据服务 / 库存服务），用 Feign 或 RestTemplate 透传 XID，进一步贴近微服务场景。
- 增加盘点单与库存锁定、Excel 导入、定时任务。
- 接入登录/RBAC，补充 JUnit 集成测试与 CI。
- 将 `alerts` 改为跨库可伸缩方案。

## 相关文件

- 冒烟测试：`scripts/smoke-test.ps1`
- OpenAPI / Postman 导入：`docs/openapi.json`
- Arthas trace：`docs/arthas-wms-audit-trace.txt`
- 数据库脚本：`sql/init.sql`

## 参考

- [Apache Seata 文档](https://seata.apache.org/zh-cn/docs/overview/what-is-seata/)
- [Apache CXF Spring Boot Starter](https://central.sonatype.com/artifact/org.apache.cxf/cxf-spring-boot-starter-jaxws)
- [Arthas 文档](https://arthas.aliyun.com/doc/)
