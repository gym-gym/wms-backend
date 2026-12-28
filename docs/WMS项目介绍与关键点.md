# WMS 仓储管理系统：项目介绍、流程与关键点

> 项目路径：`E:\deepseek top work\06_计算机简历生成\项目源码\wms`
> 端口：8081；Seata TC：8091
> 说明：用于自己梳理项目、准备面试、讲清“为什么这么设计”。

## 1. 一句话介绍

WMS 是一个面向中小仓储场景的 Spring Boot 后端系统，覆盖仓库、库位、物料、入库单、出库单、库存台账、库存流水和安全库存预警；重点实现 **单应用双数据源下的 Seata AT 全局事务**、**条件更新防超卖**、**AOP + Redis 审核幂等/操作日志**、**CXF 物料 WebService**。

## 2. 技术栈与规模

- Java 17（本机 JDK 21）
- Spring Boot 3.2.5
- MyBatis-Plus 3.5.5
- MySQL 8.0：`wms_doc` + `wms_inventory`
- Redis：审核幂等键
- Seata 2.7.0 AT
- Spring AOP
- Apache CXF 4.2.1（JAX-WS）
- Knife4j 4.4.0
- PowerShell 5.1 冒烟测试脚本

规模：

| 项目 | 数量 |
| --- | --- |
| 业务表 | 10 张（单据库 8 张 + 库存库 2 张；另各有 `undo_log`） |
| REST 接口 | 25 个 |
| SOAP 操作 | 2 个 |
| AOP 切面 | 2 个 |
| 冒烟检查 | 23 项，全部通过 |

## 3. 项目定位

WMS 是“仓储业务后端”，不是“微服务演示工程”：

- 它**没有拆成多个 Spring Boot 服务**；
- 它在**一个应用内配置了两个数据源**；
- 用 Seata AT 协调两个库的跨库事务；
- 所以面试时要讲“**单应用双数据源 + 跨库全局事务**”，不要讲成“多个微服务之间的分布式事务”。

这也是 WMS 和 MES 的最大区别：

| 项目 | 数据源 | 事务 | 前端 |
| --- | --- | --- | --- |
| WMS | `wms_doc` + `wms_inventory` | Seata AT 跨库全局事务 | 暂无 Vue 前端 |
| MES | 单个 `mes` 库 | Spring 本地 `@Transactional` | 有 Vue 3 管理台 |

## 4. 目录结构

```text
wms/
├── pom.xml
├── README.md
├── sql/init.sql
├── scripts/smoke-test.ps1
├── docs/
│   ├── WMS项目介绍与关键点.md        # 本文档
│   ├── arthas-wms-audit-trace.txt    # Arthas trace 证据
│   └── openapi.json                  # OpenAPI
└── src/main/java/com/example/wms/
    ├── annotation/                   # @Idempotent、@OperationLog
    ├── aspect/                       # 幂等、操作日志
    ├── config/                       # doc/inv 两个数据源 + CXF
    ├── controller/                   # 仓库/库位/物料/入库/出库/库存
    ├── dto/
    ├── entity/
    ├── mapper/doc/                   # wms_doc 库
    ├── mapper/inv/                   # wms_inventory 库
    ├── service/                      # BaseData/Inbound/Outbound/Inventory
    └── ws/                           # MaterialWebService
```

## 5. 怎么启动

### 5.1 前置条件

- MySQL 8（3306）
- Redis（6379）
- Seata TC 2.7.0（8091）
- JDK 17+、Maven 3.8+
- WMS 默认端口：8081

### 5.2 启动 Seata

```text
E:\deepseek top work\06_计算机简历生成\tools\seata\apache-seata-2.7.0-incubating-bin\seata-server\bin\seata-server.bat
```

确认 8091 监听后再启动 WMS。

### 5.3 初始化数据库

```powershell
cd "E:\deepseek top work\06_计算机简历生成\项目源码\wms"
mysql -uroot -p123456 --default-character-set=utf8mb4 < sql\init.sql
```

初始化 `wms_doc`、`wms_inventory` 两个库，以及演示数据、Seata `undo_log`。

### 5.4 启动 WMS

IDEA：运行 `com.example.wms.WmsApplication`。

命令行：

```powershell
cd "E:\deepseek top work\06_计算机简历生成\项目源码\wms"
mvn spring-boot:run
```

或：

```powershell
& "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot\bin\java.exe" -jar "target\wms-1.0.0.jar"
```

### 5.5 访问地址

- Knife4j：<http://localhost:8081/doc.html>
- OpenAPI：<http://localhost:8081/v3/api-docs>
- 物料 WSDL：<http://localhost:8081/ws/material?wsdl>
- 冒烟测试：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
```

WMS **目前没有 Vue 前端**，只有后端和接口文档。

## 6. 数据模型

### 6.1 两个数据库

```text
wms_doc（基础资料 / 单据 / 操作日志）
├── wms_warehouse            仓库
├── wms_location             库位
├── wms_material             物料（含 safety_stock）
├── wms_inbound_order        入库单
├── wms_inbound_item         入库明细
├── wms_outbound_order       出库单
├── wms_outbound_item        出库明细
├── wms_operation_log        操作日志
└── undo_log                 Seata AT 回滚日志

wms_inventory（库存 / 流水）
├── wms_inventory            库存台账
├── wms_inventory_txn        库存流水
└── undo_log                 Seata AT 回滚日志
```

### 6.2 关键字段与约束

| 表 | 关键点 |
| --- | --- |
| `wms_warehouse` | `code` 唯一 |
| `wms_location` | `(warehouse_id, code)` 唯一，库位属于仓库 |
| `wms_material` | `code` 唯一；`safety_stock` 用于预警 |
| `wms_inbound_order` / `wms_outbound_order` | `order_no` 唯一；状态 0 草稿 / 1 已审核 / 2 已作废 |
| `wms_inbound_item` / `wms_outbound_item` | 物料、库位、数量、批次 |
| `wms_inventory` | `(warehouse_id, location_id, material_id, batch_no)` 唯一；`CHECK (quantity >= 0)` |
| `wms_inventory_txn` | `biz_type` 为 `INBOUND`/`OUTBOUND`；记录 `change_qty`、`balance_qty` |

库存一行由“仓库 + 库位 + 物料 + 批次”定位，数量变动必须同时写一条流水。

## 7. 业务流程

### 7.1 状态机

```text
入库单 / 出库单：
  0 草稿 ──审核成功──> 1 已审核
  0 草稿 ──作废────> 2 已作废

库存：
  入库：库存增加 + 正数流水
  出库：库存减少 + 负数流水
```

只有草稿状态的单据可以审核或作废；已审核、已作废单据不能再次审核。

### 7.2 入库流程

1. 新建入库单：校验仓库、物料、库位；仓库与库位必须匹配；单据状态 0，明细写明物料/库位/数量/批次；
2. 审核入库：
   - 校验单据存在、状态为 0、明细不为空；
   - 把单据状态从 0 改为 1（条件更新，防空改）；
   - 对每条明细执行 `increase`：
     - 已有库存行：`quantity = quantity + qty`；
     - 没有库存行：插入一条新库存；
   - 记录一条 `INBOUND` 流水，`change_qty` 为正数；
   - 以上两个库的操作在同一个 Seata 全局事务里。

### 7.3 出库流程

1. 新建出库单：字段与入库类似，另外有收货人 `receiver`；
2. 审核出库：
   - 校验单据状态 0、明细不为空；
   - 把单据状态改为 1；
   - 对每条明细执行 `deduct`：
     - `UPDATE ... WHERE quantity >= qty`；
     - 更新行数为 0 说明库存不足，直接抛业务异常；
   - 记录一条 `OUTBOUND` 流水，`change_qty` 为负数；
   - 任一物料失败，整个全局事务回滚。

### 7.4 作废

只有草稿状态的入库单/出库单可以作废：

```java
int rows = orderMapper.update(null, new LambdaUpdateWrapper<...>()
        .eq(..., id)
        .eq(..., 0)
        .set(..., 2));
if (rows == 0) {
    throw new BusinessException(400, "单据状态已变化，请刷新后重试");
}
```

### 7.5 库存查询与预警

- 库存分页：按仓库、物料筛选；
- 流水分页：按物料、业务单号筛选；
- 预警：库存数量 < 物料 `safety_stock`；
- 因为库存和物料在两个库，当前预警是“先取库存，再批量取物料，在内存中过滤”，演示规模够用；生产环境可改为定时任务、宽表或独立查询服务。

### 7.6 SOAP（模拟 ERP）

WSDL：

```text
http://localhost:8081/ws/material?wsdl
```

| 操作 | 说明 |
| --- | --- |
| `syncMaterial(code, name, spec, unit)` | 按 `code` 新增或更新物料，返回 `OK:code` |
| `listMaterials()` | 返回 `code|name|spec|unit`，多个物料用分号分隔 |

## 8. 关键设计

### 8.1 为什么用 Seata AT？

WMS 的单据、基础资料在 `wms_doc`，库存在 `wms_inventory`。一次审核需要：

```text
改单据状态（wms_doc）
+ 加/减库存（wms_inventory）
+ 写库存流水（wms_inventory）
```

如果不用全局事务，库存操作失败时单据可能已经是“已审核”，造成账实不一致。Seata AT 通过全局事务协调两个库，失败时回滚已完成分支。

### 8.2 双数据源怎么配？

两个配置类：

- `DocDataSourceConfig`：`spring.datasource.doc` → `DataSourceProxy` → `docSqlSessionFactory` / `docTransactionManager` / `docTransactionTemplate`；
- `InventoryDataSourceConfig`：`spring.datasource.inventory` → `DataSourceProxy` → 对应的一组 Bean。

关键配置：

```yaml
spring:
  autoconfigure:
    exclude:
      - org.apache.seata.spring.boot.autoconfigure.SeataSpringFenceAutoConfiguration

seata:
  enabled: true
  application-id: wms-app
  tx-service-group: wms-tx-group
  enable-auto-data-source-proxy: false
  service:
    vgroup-mapping:
      wms-tx-group: default
    grouplist:
      default: 127.0.0.1:8091
```

为什么转义 fence 自动配置？

- 项目用 AT，不用 TCC fence；
- 双数据源下自动配置容易报“找不到唯一 DataSource”；
- 手动 `DataSourceProxy` + 关闭自动代理 + 排除 fence，启动和回滚都验证通过。

### 8.3 防超卖：条件 UPDATE + 唯一约束 + CHECK

出库 SQL：

```sql
UPDATE wms_inventory
SET quantity = quantity - #{qty}, updated_at = NOW()
WHERE warehouse_id = #{warehouseId}
  AND location_id = #{locationId}
  AND material_id = #{materialId}
  AND batch_no = #{batchNo}
  AND quantity >= #{qty}
```

三个保护：

1. **条件更新**：只有库存足够才更新，更新行数为 0 直接失败；
2. **唯一约束**：`(warehouse_id, location_id, material_id, batch_no)` 唯一，保证库存行不重复；
3. **CHECK 约束**：数据库层面 `quantity >= 0`，作为最后一道防线。

### 8.4 审核幂等

```java
@GlobalTransactional(name = "wms-outbound-audit", rollbackFor = Exception.class)
@Idempotent(prefix = "wms:outbound:audit", key = "#id", ttlSeconds = 30)
public Map<String, Object> audit(Long id, String operator) { ... }
```

- AOP 切面用 Redis `SETNX`，key 为 `wms:outbound:audit:{id}`；
- 30 秒内重复审核返回 409；
- 业务失败时切面删除 key，修正后可以重试；
- 审核接口本身还有“只允许草稿状态”的条件更新，属于第二层保护。

注意：Redis 只做幂等，不做库存扣减；库存最终以数据库为准。

### 8.5 操作日志

`@OperationLog` 切面写 `wms_operation_log`：

- 记录操作人（`X-Operator`）、动作、方法、耗时；
- 写日志失败只打应用日志，不影响业务返回；
- 注意和 Seata 全局事务的分工：业务失败时业务数据回滚，操作日志是审计记录，不参与业务回滚。

### 8.6 为什么用 TransactionTemplate？

审核方法里有两条分支：

- 单据库：`docTransactionTemplate`；
- 库存库：`invTransactionTemplate`。

每个 `TransactionTemplate` 绑定自己的 `DataSourceTransactionManager`，明确地在各自的库上执行本地事务；外层由 `@GlobalTransactional` 开启全局事务，把两个分支纳入同一个 XID。

这也是 WMS 的难点：**一个 JVM 内有多个 DataSource、多个 SqlSessionFactory、多个事务管理器**，Spring 的默认自动配置不能直接套用。

## 9. 关键代码

### 9.1 入库审核

文件：`src/main/java/com/example/wms/service/InboundService.java`

```java
@GlobalTransactional(name = "wms-inbound-audit", rollbackFor = Exception.class)
@Idempotent(prefix = "wms:inbound:audit", key = "#id", ttlSeconds = 30)
public Map<String, Object> audit(Long id, String operator) {
    InboundOrder order = orderMapper.selectById(id);
    if (order == null) {
        throw new BusinessException(404, "入库单不存在");
    }
    if (!Integer.valueOf(0).equals(order.getStatus())) {
        throw new BusinessException(400, "只有草稿状态的入库单可以审核");
    }
    List<InboundItem> items = itemMapper.selectList(
            new LambdaQueryWrapper<InboundItem>().eq(InboundItem::getOrderId, id));
    if (items.isEmpty()) {
        throw new BusinessException(400, "入库单没有明细");
    }

    docTx.executeWithoutResult(status -> {
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<InboundOrder>()
                .eq(InboundOrder::getId, id)
                .eq(InboundOrder::getStatus, 0)
                .set(InboundOrder::getStatus, 1)
                .set(InboundOrder::getAuditedAt, LocalDateTime.now()));
        if (rows == 0) {
            throw new BusinessException(400, "入库单状态已变化，请刷新后重试");
        }
    });

    invTx.executeWithoutResult(status -> {
        for (InboundItem item : items) {
            int updated = inventoryMapper.increase(...);
            if (updated == 0) {
                // 插入新的库存行
            }
            // 查询余额，插入 INBOUND 流水
        }
    });
    ...
}
```

### 9.2 出库审核

文件：`src/main/java/com/example/wms/service/OutboundService.java`

```java
@GlobalTransactional(name = "wms-outbound-audit", rollbackFor = Exception.class)
@Idempotent(prefix = "wms:outbound:audit", key = "#id", ttlSeconds = 30)
public Map<String, Object> audit(Long id, String operator) {
    // 校验单据为草稿、明细非空
    // 用 docTx 条件更新状态 0 -> 1
    invTx.executeWithoutResult(status -> {
        for (OutboundItem item : items) {
            int updated = inventoryMapper.deduct(...);
            if (updated == 0) {
                throw new BusinessException(400,
                        "库存不足: materialId=" + item.getMaterialId()
                                + ", locationId=" + item.getLocationId()
                                + ", batchNo=" + batchNo);
            }
            // 查询余额，插入 OUTBOUND 流水（change_qty 为负数）
        }
    });
}
```

### 9.3 库存原子更新

文件：`src/main/java/com/example/wms/mapper/inv/InventoryMapper.java`

```java
@Update("UPDATE wms_inventory SET quantity = quantity - #{qty}, updated_at = NOW() " +
        "WHERE warehouse_id = #{warehouseId} AND location_id = #{locationId} " +
        "AND material_id = #{materialId} AND batch_no = #{batchNo} AND quantity >= #{qty}")
int deduct(@Param("warehouseId") Long warehouseId,
           @Param("locationId") Long locationId,
           @Param("materialId") Long materialId,
           @Param("batchNo") String batchNo,
           @Param("qty") Integer qty);

@Update("UPDATE wms_inventory SET quantity = quantity + #{qty}, updated_at = NOW() " +
        "WHERE warehouse_id = #{warehouseId} AND location_id = #{locationId} " +
        "AND material_id = #{materialId} AND batch_no = #{batchNo}")
int increase(...);
```

### 9.4 数据源代理

文件：`src/main/java/com/example/wms/config/DocDataSourceConfig.java`

```java
@Bean(name = "docRawDataSource")
@ConfigurationProperties(prefix = "spring.datasource.doc")
public DataSource docRawDataSource() {
    return DataSourceBuilder.create().type(HikariDataSource.class).build();
}

@Bean(name = "docDataSource")
public DataSourceProxy docDataSource(@Qualifier("docRawDataSource") DataSource raw) {
    return new DataSourceProxy(raw);
}
```

`InventoryDataSourceConfig` 同理，只是前缀和 Bean 名称换成 `inventory` / `inv`。

### 9.5 幂等切面

与 MES 相同，`IdempotentAspect` 基于 Redis SETNX；WMS 审核键的前缀和 TTL 是：

```java
@Idempotent(prefix = "wms:inbound:audit", key = "#id", ttlSeconds = 30)
@Idempotent(prefix = "wms:outbound:audit", key = "#id", ttlSeconds = 30)
```

### 9.6 物料 WebService

文件：`src/main/java/com/example/wms/ws/MaterialWebServiceImpl.java`

- `syncMaterial` 按物料编码 upsert；
- `listMaterials` 返回全量物料，格式为 `code|name|spec|unit`，用分号分隔。

## 10. 验证记录

文件：`docs/arthas-wms-audit-trace.txt`

冒烟测试 **23/23 PASS**，包括：

- 基础资料 CRUD；
- 入库单创建与审核，库存增加、流水正数；
- 重复审核返回 409，库存不重复增加；
- 出库单创建与审核，库存减少、流水负数；
- 写错批次/库存不足返回 400；
- Seata 回滚：出库单第 1 个物料库存够、第 2 个库存不足 → 单据回到草稿、第 1 个物料库存不变、失败单无流水；
- 作废草稿；
- 库存查询、流水查询、安全库存预警；
- SOAP `syncMaterial`、`listMaterials`。

Arthas trace 数据：

- `InboundService.audit` 代理耗时约 **122.96 ms**；
- 方法体约 **61.57 ms**；
- 两个 `TransactionTemplate` 分支约 **17.62 ms / 33.37 ms**。

## 11. 面试常问

### 问：为什么用 Seata？

> 单据在 `wms_doc`，库存在 `wms_inventory`；审核出库要同时改单据状态、扣库存、写流水。单库本地事务保证不了两个库的一致性，所以用 Seata AT 做跨库全局事务，库存失败时单据状态也能回滚。

### 问：是微服务还是单体？

> 是**单应用 + 双数据源**，不是微服务。Seata 的 XID 在同一个 JVM 内传播；项目没有 Feign、Nacos、Gateway。

### 问：Seata AT 怎么回滚？

> 两个数据源都手动包成 `DataSourceProxy`；审核入口加 `@GlobalTransactional`；库存失败时 Seata 根据两个库的 `undo_log` 回滚已经完成的分支。

### 问：为什么重复审核返回 409？

> AOP + Redis SETNX 拦截同一个单据的重复审核，key 在 30 秒内只能设成功一次；数据库层的“只允许草稿状态审核”是第二层保护。

### 问：怎么防止超卖？

> 出库不是先查库存再减，而是用一条条件 UPDATE：`WHERE quantity >= #{qty}`；更新行数为 0 就抛异常，整个全局事务回滚。库存表还有唯一约束和 `quantity >= 0` 的 CHECK。

### 问：为什么库存行要带批次？

> 同一物料在不同批次/库位分开管理；库存唯一键是“仓库 + 库位 + 物料 + 批次”，流水也记录批次。

### 问：为什么库存预警在内存里过滤？

> 物料在 `wms_doc`，库存在 `wms_inventory`，不能直接跨库 JOIN；演示规模下先查库存、批量查物料、内存过滤，生产环境应改定时任务/宽表/独立查询服务。

### 问：Seata 和本地事务怎么选？

> MES 只有一个 `mes` 库，用 Spring 本地事务；WMS 有两个库，所以用 Seata AT。单库用分布式事务会增加复杂度，没有必要。

### 问：为什么用 TransactionTemplate？

> 每个数据源有自己的事务管理器；`TransactionTemplate` 可以明确指定在 `doc` 还是 `inv` 上执行本地事务，外层再由 `@GlobalTransactional` 统一协调。

### 问：这个项目最难的地方？

> 双数据源 + Seata 自动配置冲突：项目里使用手动 `DataSourceProxy`、关闭自动数据源代理、排除 `SeataSpringFenceAutoConfiguration`，避免“多个 DataSource 找不到唯一 Bean”等启动问题；然后通过冒烟断言验证回滚。

## 12. 已知限制与可改进点

- 只有后端，没有前端页面；
- 单应用双数据源，不是独立微服务；TC 使用 file store，适合学习/演示；
- 没有登录与 RBAC，操作人来自 `X-Operator`；
- 盘点、库存锁定等都未实现；
- 库存预警跨库内存过滤，生产可改宽表/定时任务；
- 测试是 PowerShell 冒烟测试，不是 JUnit；
- 没有完整的 Spring Cloud 服务治理。

## 13. 简历/面试数字速记

| 项目 | 数字 |
| --- | --- |
| WMS 业务表 | 10（单据库 8 + 库存库 2，另各库 `undo_log`） |
| WMS REST | 25 |
| WMS SOAP | 2 |
| 冒烟 | 23/23 |
| 幂等 TTL | 30 秒 |
| Arthas | 审核代理约 122.96 ms，方法体约 61.57 ms |

> 记住一句话：**“WMS 是一个单应用双数据源项目，核心是 Seata AT 跨库全局事务 + 条件更新防超卖 + AOP/Redis 幂等，不是微服务。”**
