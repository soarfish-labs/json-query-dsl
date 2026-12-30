# JSON Query to SQL

[English](README.md) | 简体中文

JSON Query to SQL 是一个 Java 8+ SDK。前端用 JSON 提交筛选、排序和分页条件，后端用 schema 定义可查询的字段和表关系。SDK 生成参数化 SQL 和有序参数，应用使用自己的数据库客户端执行查询。

例如，查询居住在巴黎的客户，每页 5 条，取第 3 页。

```json
{
  "table": "customer",
  "select": ["id"],
  "where": {"type": "compare", "field": "city", "op": "eq", "value": "Paris"},
  "orderBy": ["id"],
  "pageNum": 3,
  "pageSize": 5
}
```

```text
SELECT c.id AS id FROM customer c WHERE (c.city = ?) ORDER BY id ASC LIMIT ? OFFSET ?
[Paris, 5, 10]
SELECT COUNT(1) FROM customer c WHERE (c.city = ?)
[Paris]
```

[查询 DSL 参考](docs/query-dsl.md)说明了 JSON 查询字段、schema、运算符和查询限制。也可以用 [Java 链式查询](examples/core/README.md#java-链式查询)构造 `QuerySpec`，再调用 `engine.compile(query)`。

## 引入 SDK

要试用 `QueryBuilder`、多列关联、PostgreSQL、Oracle、SQL Server 方言和新增聚合指标，请在仓库根目录运行 `mvn install`，并在自己的 Maven 项目中使用 `0.2.0-SNAPSHOT`。

在项目的 `pom.xml` 中添加 [JSON Query to SQL 0.1.0](https://central.sonatype.com/artifact/io.github.soarfishlabs/json-query-to-sql/0.1.0) 依赖。Maven 会自动下载 SDK 和所需的 JSON、YAML 解析器。

```xml
<dependency>
    <groupId>io.github.soarfishlabs</groupId>
    <artifactId>json-query-to-sql</artifactId>
    <version>0.1.0</version>
</dependency>
```

如果 Gradle 项目已配置 `mavenCentral()`，在 `dependencies` 中添加以下依赖。

```kotlin
implementation("io.github.soarfishlabs:json-query-to-sql:0.1.0")
```

## 运行示例

所有示例都使用本地构建的 SDK。运行前，先在仓库根目录执行 `mvn install`。

| 示例 | 演示内容 | 在仓库根目录运行 |
| --- | --- | --- |
| [SDK 核心用法](examples/core/) | JSON 与 Java 链式查询、分页、条件、关联、六种聚合和引擎扩展 | `mvn -f examples/core/pom.xml test` |
| [MyBatis](examples/mybatis-provider/) | 用 `@SelectProvider` 绑定参数，按城市分组分页并统计符合条件的分组数 | `mvn -f examples/mybatis-provider/pom.xml compile exec:java` |
| [Spring Boot](examples/spring-boot/) | 在本机接收 `POST /query`，用 `JdbcTemplate` 执行数据查询和计数查询 | `mvn -f examples/spring-boot/pom.xml spring-boot:run` |

Spring Boot 启动后，在另一个终端从仓库根目录发送[示例请求](examples/spring-boot/src/test/resources/page.json)。Windows PowerShell 请用 `curl.exe`。

```sh
curl -H "Content-Type: application/json" --data-binary "@examples/spring-boot/src/test/resources/page.json" http://127.0.0.1:8080/query
```

## 测试

运行 `mvn test` 执行默认测试套件，也可以用 `mvn test -Dgroups=parse` 按 JUnit 标签选择测试。

| 标签 | 测试范围 |
| --- | --- |
| `parse` | JSON 输入、查询字段和过滤条件校验 |
| `compile` | SQL 生成、结果列元数据和查询限制 |
| `schema` | YAML 加载、内存元数据和基于 schema 生成 SQL |
| `extension` | 自定义运算符、指标、拦截器、条件扩展和方言 |
| `integration` | 通过公开 API 编译查询、验证共用约束，以及通过 JDBC 在 H2 中执行 SQL |

运行 `mvn verify` 检查整个 SDK 的行覆盖率和分支覆盖率是否均达到 90%。JaCoCo 将 HTML 报告写入 `target/site/jacoco/index.html`。GitHub Actions 在 Java 8 和 Java 21 上验证 SDK 和所有示例，数据库集成测试使用 Java 21。

## 数据库兼容性

通过 `DslEngine.builder().schema(schema).dialect(new PostgreSqlDialect()).build()` 选择方言。内置方言位于 `org.jsonquerydsl.compile` 包。默认测试使用 H2 2.2.224，包含 PostgreSQL、Oracle、SQL Server 兼容模式。

| 数据库 | 方言 | 真实数据库测试 | 环境变量前缀 |
| --- | --- | --- | --- |
| H2 | `AnsiSqlDialect`（默认） | `mvn verify` | 无 |
| MySQL 8.4 | `MySqlDialect` | `mvn -Pmysql-it verify` | `JSON_QUERY_DSL_MYSQL` |
| PostgreSQL | `PostgreSqlDialect` | `mvn -Ppostgresql-it verify` | `JSON_QUERY_DSL_POSTGRESQL` |
| Oracle 12c+ | `OracleDialect` | `mvn -Poracle-it verify` | `JSON_QUERY_DSL_ORACLE` |
| SQL Server 2012+ | `SqlServerDialect` | `mvn -Psqlserver-it verify` | `JSON_QUERY_DSL_SQLSERVER` |

在前缀后分别加 `_URL`、`_USER`、`_PASSWORD`，配置测试库 JDBC URL、用户名和密码。MySQL 测试需要创建临时表的权限。其他外部数据库测试会创建、写入并删除随机命名的测试表，请使用独立测试库和具备相应权限的账号。Oracle 账号还需表空间配额。相关驱动仅用于测试。

默认方言和 MySQL 方言拒绝 `FULL JOIN`。PostgreSQL 和 Oracle 按原样引用物理名称，请使用数据库内实际存储的大小写。SQL Server 在缺少排序时补充 `ORDER BY (SELECT NULL)`。要稳定分页，请在 `orderBy` 中提供能唯一确定顺序的字段。其他数据库可以实现 `SqlDialect`，使用 `renderPagination` 控制分页语法及参数顺序。

## 聚合指标

在 `metrics` 中使用 `record_count`、`count_distinct:id`、`sum:amount`、`avg:amount`、`min:amount` 或 `max:amount`。关联字段可写成 `sum:p.amount`。在 `having` 和 `orderBy` 中使用完整指标名。

`sum` 和 `avg` 仅接受整数或小数，结果列标记为 `DECIMAL`。`min` 和 `max` 还接受字符串、日期和时间戳，结果列保留源字段类型。这四个函数要求源字段可返回。详见[指标规则](docs/query-dsl.md#metrics)。

## 编译查询

在使用 SDK 的项目中，将以下 schema 保存为 `src/main/resources/query-schema.yml`。

```yaml
tables:
  - name: customer
    alias: c
    fields:
      - {id: id, column: id, type: INTEGER}
      - {id: city, column: city, type: STRING}
```

将以下示例保存为 `src/main/java/QueryExample.java`。

```java
import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;

public class QueryExample {

    public static void main(String[] args) {
        YamlQuerySchema schema = YamlQuerySchema.fromClasspath("/query-schema.yml");
        DslEngine engine = DslEngine.builder().schema(schema).build();
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"Paris\"},"
                + "\"orderBy\":[\"id\"],\"pageNum\":3,\"pageSize\":5}");

        System.out.println(plan.sql());
        System.out.println(plan.parameters());
        System.out.println(plan.countSql());
        System.out.println(plan.countParameters());
    }
}
```

新建 Java 8 项目时，使用 `maven-compiler-plugin` 3.13.0，并将 `maven.compiler.release` 设置为 `8`。在使用 SDK 的项目中运行示例。

```sh
mvn compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=QueryExample"
```

按列表顺序将 `parameters()` 绑定到 `sql()` 的占位符。执行计数查询时，将 `countParameters()` 绑定到 `countSql()` 的占位符。将 `countMode` 设为 `NONE` 可省略计数查询。

用 `parse` 获取结构化查询模型，用 `compile` 编译已有的 `QuerySpec`，或用 `query` 一次完成解析和编译。查询支持字段投影、过滤、schema 中定义的连接、分组聚合、排序和分页。应用也可以提供自己的 `QuerySchema` 实现。

在 schema 中定义[多列关联](examples/core/README.md#多列关联)，`joins` 和 `exists` 就能共用同一组条件。例如，按客户 ID 和租户 ID 匹配订单，同时排除已删除的订单。

用 `SqlDialect` 适配目标数据库的 SQL 语法，通过 `DslEngineBuilder` 注册自定义运算符、指标或编译扩展。

## 参与贡献

分支命名、提交与合并要求、版本管理见[贡献指南](CONTRIBUTING.md)。

## 许可证

本项目采用 [Apache License 2.0](LICENSE)。
