# JSON 查询、Java 链式查询和引擎扩展

先看 [分页](src/test/resources/dsl/basic/page.json)、[六种聚合](src/test/resources/dsl/aggregate/summary.json)、[Java 链式查询](#java-链式查询) 或 [Java 扩展](#java-扩展)。示例使用[客户、订单、退款三张表](src/test/resources/dsl/schema.yml)和[固定数据](src/test/resources/dsl/data.sql)。

## 运行

在仓库根目录安装当前源码构建的 SDK，再运行示例。

```sh
mvn install
mvn -f examples/core/pom.xml test
```

在 IDE 中运行测试方法，也可以用 Maven 单独运行链式查询示例。

```sh
mvn -f examples/core/pom.xml "-Dtest=DslTest#fluentQuery" test
```

[DslTest](src/test/java/org/jsonquerydsl/examples/DslTest.java) 列出预期结果，[Examples](src/test/java/org/jsonquerydsl/examples/Examples.java) 展示 JDBC 参数绑定。

```java
QuerySchema schema = YamlQuerySchema.fromClasspath("/dsl/schema.yml");
DslEngine engine = DslEngine.builder().schema(schema).build();
SqlPlan plan = engine.query(json);  // json 为下方内置查询的 JSON 文本
```

## DSL

| 场景 | 打开 JSON | 看点 |
| --- | --- | --- |
| 选列 | [指定列](src/test/resources/dsl/basic/projection.json) · [省略 select](src/test/resources/dsl/basic/default-fields.json) | 逻辑字段映射。省略 `select` 时只返回主表允许返回的字段 |
| 分页 | [普通分页](../spring-boot/src/test/resources/page.json) · [跳过总数](src/test/resources/dsl/basic/page.json) | 页码从 1 开始。`countMode` 设为 `NONE` 时只查当前页 |
| 条件 | [组合逻辑](src/test/resources/dsl/filter/logic.json) | `and`、`or`、`not`、`eq`、`like`、`is_null` |
| 取值 | [列表和闭区间](src/test/resources/dsl/filter/lists.json) · [半开区间](src/test/resources/dsl/filter/range.json) | `in`、`not_in`、`between` 用 `values`，`neq`、`gte`、`lt` 用 `value` |
| 存在性 | [嵌套 exists](src/test/resources/dsl/filter/exists.json) | 找有退款金额 ≤ 20 的客户，每位客户只返回一次 |
| 关联 | [LEFT](src/test/resources/dsl/join/left.json) · [多级 INNER](src/test/resources/dsl/join/multi.json) | 保留没有订单的客户，或用 `alias` 和 `from` 连接到退款表 |
| 对账 | [RIGHT](src/test/resources/dsl/join/right.json) · [FULL](src/test/resources/dsl/join/full.json) | 查找无订单的退款，或保留两边的未匹配记录 |
| 整表统计 | [六种聚合](src/test/resources/dsl/aggregate/summary.json) | 6 笔订单、4 个不同的客户 ID，金额合计 600、平均 100、最小 30、最大 200 |
| 分组统计 | [按城市汇总](src/test/resources/dsl/aggregate/by-city.json) · [分组分页](../mybatis-provider/src/main/resources/query.json) | `where` 先筛明细，`having` 再筛分组。汇总示例按指标排序 |
| 自定义 | [忽略大小写](src/test/resources/dsl/custom/ieq.json) · [金额极差](src/test/resources/dsl/custom/amount-range.json) | 先注册下方对应的运算符或指标 |

`record_count` 统计输入行数，`count_distinct:customerId` 统计去重客户数。`sum`、`avg`、`min`、`max` 分别计算合计、平均值、最小值和最大值。

`countSql()` 统计分页前的结果行数。整表统计示例返回 1 行，分组分页示例统计通过 `having` 的分组数。

### 多列关联

[左连接](src/test/resources/dsl/join/left.json)和[嵌套 exists](src/test/resources/dsl/filter/exists.json) 共用 [purchases](src/test/resources/dsl/schema.yml#L23) 关系。`on` 用 `AND` 组合物理列条件，列对默认使用 `eq`，固定值 `0` 通过参数绑定。

```sql
ON c.id = t1.customer_id AND c.tenant_id = t1.tenant_id AND t1.deleted = ?
```

左连接中，Alice 只匹配订单 101，订单 102 属于其他租户。Dan 唯一的订单 105 已删除，因此保留 Dan，订单 ID 返回 `NULL`。直接查询订单表时不应用此关系。单列关联见同一份配置中的 `refunds`。

## Java 链式查询

[fluentQuery](src/test/java/org/jsonquerydsl/examples/DslTest.java#L47) 查询活跃客户及其订单。复用上面的 `engine`，静态导入 `org.jsonquerydsl.Conditions.eq`。

```java
QuerySpec query = QueryBuilder.from("customer")
        .select("id", "p.id")
        .leftJoin("purchases", "p")
        .where(eq("status", "ACTIVE"))
        .orderByDesc("id")
        .orderByDesc("p.id")
        .page(2, 2)
        .build();
SqlPlan plan = engine.compile(query);
```

按客户 ID 和订单 ID 依次降序排列。左连接共 5 行，每页 2 行，第 2 页是客户 2 的订单 106 和 103。

## Java 扩展

| 分类 | 运行方法 | 用法 |
| --- | --- | --- |
| 元数据 | [fieldPermissions](src/test/java/org/jsonquerydsl/examples/EngineTest.java#L56) | 用 `InMemoryQuerySchema` 设置 `queryable` 和 `returnable` |
| 元数据 | [customerOnlySchema](src/test/java/org/jsonquerydsl/examples/EngineTest.java#L79) | 实现 `QuerySchema`，按入口限制可见表和关联 |
| 输入与限额 | [mapToPlan](src/test/java/org/jsonquerydsl/examples/EngineTest.java#L32) | `parse(Map)` → 修改 `QuerySpec` → `compile`，配置 `QueryLimits`、读取 `pageNote()` |
| 解析 | [acceptTraceIdAndSetPageDefault](src/test/java/org/jsonquerydsl/examples/ParsingTest.java#L29) | `ParseInterceptor` 补默认值，`UnknownKeyHandler` 只放行顶层 `traceId` |
| 运算符 | [compareCleanedTextIgnoringCase](src/test/java/org/jsonquerydsl/examples/ParsingTest.java#L61) | `ScalarCoercion` 清理输入，`FilterOperator` + `OperatorRenderer` 注册 `ieq` |
| 指标 | [amountRangeMetric](src/test/java/org/jsonquerydsl/examples/CompilationTest.java#L31) | `MetricFunction` 用 `ColumnResolver` 取列，计算金额极差 200 − 30 = 170 |
| 服务端条件 | [customerFilters](src/test/java/org/jsonquerydsl/examples/CompilationTest.java#L64) | `PredicateContributor` 返回条件树，`ClauseContributor` 用 `ctx.bind` 绑定 SQL 参数 |
| 编译 | [lookupInterceptor](src/test/java/org/jsonquerydsl/examples/CompilationTest.java#L85) | `CompileInterceptor` 编译前关闭计数，编译后读取列数 |
| 表名与方言 | [fullJoinWithBusinessAliases](src/test/java/org/jsonquerydsl/examples/DialectTest.java#L27) | `SqlTableNaming.provided` 自定义 SQL 别名，切换 PostgreSQL、Oracle、SQL Server |
| 分页方言 | [offsetFirstPagination](src/test/java/org/jsonquerydsl/examples/DialectTest.java#L50) | 实现 `SqlDialect`，按占位符顺序先绑定偏移量再绑定条数 |

同类拦截器按 `order()` 从小到大执行前置方法，后置方法顺序相反。自定义指标请避开内置名称，注册表使用第一个匹配项。

默认使用 H2。全连接示例只检查三种方言生成的 SQL。更多规则见 [DSL 参考](../../docs/query-dsl.md)。
