# 查询示例

先看 [分页](dsl/basic/page.json)、[六种聚合](dsl/aggregate/summary.json) 或 [Java 扩展](#java-扩展)。示例使用[客户、订单、退款三张表](dsl/schema.yml)和[固定数据](dsl/data.sql)。

## 运行

在仓库根目录执行。第一步把当前源码安装到本地 Maven 仓库，已发布的 0.1.0 缺少新聚合和方言。

```sh
mvn install
mvn -f examples/pom.xml test
```

在 IDE 中点开下方方法单独运行，或用 `mvn -f examples/pom.xml "-Dtest=CompilationTest#amountRangeMetric" test` 只看金额极差。[DslTest](java/org/jsonquerydsl/examples/DslTest.java) 列出预期结果，[Examples](java/org/jsonquerydsl/examples/Examples.java) 展示 JDBC 参数绑定。

```java
QuerySchema schema = YamlQuerySchema.fromClasspath("/dsl/schema.yml");
DslEngine engine = DslEngine.builder().schema(schema).build();
SqlPlan plan = engine.query(json);  // json 为下方内置查询的 JSON 文本
```

## DSL

| 场景 | 打开 JSON | 看点 |
| --- | --- | --- |
| 选列 | [指定列](dsl/basic/projection.json) · [省略 select](dsl/basic/default-fields.json) | 逻辑字段映射，省略选列时用下方 `fieldPermissions` 查看可返回字段 |
| 分页 | [普通分页](spring-boot/src/test/resources/page.json) · [跳过总数](dsl/basic/page.json) | 页码从 1 开始。金额降序、ID 升序，取第 3 页的两条订单 |
| 条件 | [组合逻辑](dsl/filter/logic.json) | `and`、`or`、`not`、`eq`、`like`、`is_null` |
| 取值 | [列表和闭区间](dsl/filter/lists.json) · [半开区间](dsl/filter/range.json) | `in`、`not_in`、`between` 用 `values`，`neq`、`gte`、`lt` 用 `value` |
| 存在性 | [嵌套 exists](dsl/filter/exists.json) | 找有退款金额 ≤ 20 的客户，每位客户只返回一次 |
| 关联 | [LEFT](dsl/join/left.json) · [多级 INNER](dsl/join/multi.json) | 保留没有订单的客户，或用 `alias` 和 `from` 连接到退款表 |
| 对账 | [RIGHT](dsl/join/right.json) · [FULL](dsl/join/full.json) | 查找无订单的退款，或保留两边的未匹配记录 |
| 整表统计 | [六种聚合](dsl/aggregate/summary.json) | 6 笔订单、4 位客户，金额合计 600、平均 100、最小 30、最大 200 |
| 分组统计 | [按城市汇总](dsl/aggregate/by-city.json) · [分组分页](mybatis-provider/src/main/resources/query.json) | `where` 先筛明细，`having` 再筛分组，按指标排序 |
| 自定义 | [忽略大小写](dsl/custom/ieq.json) · [金额极差](dsl/custom/amount-range.json) | 先注册下方对应的运算符或指标 |

`record_count` 统计输入行数，`count_distinct:customerId` 统计去重客户数。整表统计只返回一行，所以 `countSql()` 的执行结果是 1。分组分页时它统计通过 `having` 的分组数。

## Java 扩展

| 分类 | 运行方法 | 用法 |
| --- | --- | --- |
| 元数据 | [fieldPermissions](java/org/jsonquerydsl/examples/EngineTest.java#L56) | 用 `InMemoryQuerySchema` 设置 `queryable` 和 `returnable` |
| 元数据 | [customerOnlySchema](java/org/jsonquerydsl/examples/EngineTest.java#L79) | 实现 `QuerySchema`，按入口限制可见表和关联 |
| 输入与限额 | [mapToPlan](java/org/jsonquerydsl/examples/EngineTest.java#L32) | `parse(Map)` → 修改 `QuerySpec` → `compile`，配置 `QueryLimits`、读取 `pageNote()` |
| 解析 | [acceptTraceIdAndSetPageDefault](java/org/jsonquerydsl/examples/ParsingTest.java#L29) | `ParseInterceptor` 补默认值，`UnknownKeyHandler` 只放行顶层 `traceId` |
| 运算符 | [compareCleanedTextIgnoringCase](java/org/jsonquerydsl/examples/ParsingTest.java#L61) | `ScalarCoercion` 清理输入，`FilterOperator` + `OperatorRenderer` 注册 `ieq` |
| 指标 | [amountRangeMetric](java/org/jsonquerydsl/examples/CompilationTest.java#L33) | `MetricFunction` 用 `ColumnResolver` 取列，计算金额极差 200 − 30 = 170 |
| 服务端条件 | [customerFilters](java/org/jsonquerydsl/examples/CompilationTest.java#L66) | `PredicateContributor` 返回条件树，`ClauseContributor` 用 `ctx.bind` 绑定 SQL 参数 |
| 编译 | [lookupInterceptor](java/org/jsonquerydsl/examples/CompilationTest.java#L88) | `CompileInterceptor` 编译前关闭计数，编译后读取列数 |
| 表名与方言 | [fullJoinWithBusinessAliases](java/org/jsonquerydsl/examples/DialectTest.java#L27) | `SqlTableNaming.provided` 自定义 SQL 别名，切换 PostgreSQL、Oracle、SQL Server |
| 分页方言 | [offsetFirstPagination](java/org/jsonquerydsl/examples/DialectTest.java#L50) | 实现 `SqlDialect`，按占位符顺序先绑定偏移量再绑定条数 |

同类拦截器按 `order()` 从小到大执行前置方法，后置方法顺序相反。自定义指标请避开内置名称，注册表使用第一个匹配项。

默认使用 H2。全连接示例只检查三种方言生成的 SQL。更多规则见 [DSL 参考](../docs/query-dsl.md)。

## 框架接入

- [Spring Boot](spring-boot/) 用 `POST /query` 接收 JSON，通过 `JdbcTemplate` 查询明细与总数。
- [MyBatis](mybatis-provider/) 用 `@SelectProvider` 将 SQL 计划转换成 mapper 调用。
