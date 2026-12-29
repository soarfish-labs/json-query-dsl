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

[查询 DSL 参考](docs/query-dsl.md)说明了 JSON 查询字段、schema、运算符和查询限制。

## 引入 SDK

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

两个示例都从 Maven Central 下载 SDK，启动时自动在 H2 内存数据库中写入示例数据。如需测试本地修改的 SDK，先在仓库根目录运行 `mvn install`。

| 示例 | 演示内容 | 在仓库根目录运行 |
| --- | --- | --- |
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

运行 `mvn verify` 检查整个 SDK 的行覆盖率和分支覆盖率是否均达到 90%。JaCoCo 将 HTML 报告写入 `target/site/jacoco/index.html`。GitHub Actions 在 Java 8 和 Java 21 上验证 SDK 和两个示例，并用 Java 21 对 MySQL 8.4 运行集成测试。

## 数据库兼容性

默认方言已在嵌入式 H2 2.2.224 上验证，编译时会拒绝 `FULL` 连接。JDBC 测试分别执行数据查询和计数查询，覆盖带过滤条件的分页、连接后的字段投影、使用 `HAVING` 和 `count_distinct` 的分组查询，以及无分组的聚合查询。

使用 MySQL 8.4 时，通过 `DslEngine.builder().schema(schema).dialect(new MySqlDialect()).build()` 选择 `org.jsonquerydsl.compile.MySqlDialect`。该方言使用反引号引用标识符，编译时会拒绝 `FULL` 连接。

运行 `mvn -Pmysql-it verify` 执行包含 MySQL JDBC 回归测试的测试套件。将 `JSON_QUERY_DSL_MYSQL_URL` 设为指定数据库的 JDBC URL，通过 `JSON_QUERY_DSL_MYSQL_USER` 和 `JSON_QUERY_DSL_MYSQL_PASSWORD` 提供可以在该数据库创建临时表的账号。

使用其他数据库时，提供符合其语法的 `SqlDialect`，并通过 JDBC 验证数据查询和计数查询。用 `renderPagination` 生成分页子句，按目标数据库要求的顺序绑定参数。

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

用 `SqlDialect` 适配目标数据库的 SQL 语法，通过 `DslEngineBuilder` 注册自定义运算符、指标或编译扩展。

## 许可证

本项目采用 [Apache License 2.0](LICENSE)。
