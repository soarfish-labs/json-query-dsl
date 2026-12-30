# JSON Query to SQL

English | [简体中文](README.zh-CN.md)

JSON Query to SQL lets a Java 8+ application accept filters, sorting and pagination as JSON. The application defines the available fields and relationships in a schema. The SDK compiles a query into SQL and ordered parameters for your database client.

For example, fetch the third page of customers in Paris, five at a time.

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

The [query reference](docs/query-dsl.md) describes the JSON fields, schema, operators, and limits. In Java, use the [fluent query builder](docs/query-dsl.md#java-query-builder) to create a `QuerySpec` and pass it to `engine.compile(query)`.

## Add the SDK

To try `QueryBuilder`, composite relations, the PostgreSQL, Oracle and SQL Server dialects or the new aggregate metrics, run `mvn install` at the repository root and use version `0.2.0-SNAPSHOT` in your Maven project.

Add [JSON Query to SQL 0.1.0](https://central.sonatype.com/artifact/io.github.soarfishlabs/json-query-to-sql/0.1.0) to your `pom.xml`. Maven also downloads the JSON and YAML parsers.

```xml
<dependency>
    <groupId>io.github.soarfishlabs</groupId>
    <artifactId>json-query-to-sql</artifactId>
    <version>0.1.0</version>
</dependency>
```

For Gradle projects that use `mavenCentral()`, add this line to `dependencies`.

```kotlin
implementation("io.github.soarfishlabs:json-query-to-sql:0.1.0")
```

## Run the examples

Run `mvn install` at the repository root before running any example. All examples use the locally built SDK.

| Example | What it demonstrates | Run from the repository root |
| --- | --- | --- |
| [Core SDK](examples/core/) | JSON and Java queries, paging, filters, joins, six aggregates and engine extensions. | `mvn -f examples/core/pom.xml test` |
| [MyBatis](examples/mybatis-provider/) | Bind parameters with `@SelectProvider`, page through groups and count matching groups. | `mvn -f examples/mybatis-provider/pom.xml compile exec:java` |
| [Spring Boot](examples/spring-boot/) | Accept `POST /query` on localhost and execute both queries with `JdbcTemplate`. | `mvn -f examples/spring-boot/pom.xml spring-boot:run` |

With Spring Boot running, send the [sample request](examples/spring-boot/src/test/resources/page.json) from a second terminal. Use `curl.exe` in Windows PowerShell.

```sh
curl -H "Content-Type: application/json" --data-binary "@examples/spring-boot/src/test/resources/page.json" http://127.0.0.1:8080/query
```

## Tests

Run `mvn test` for the default test suite or `mvn test -Dgroups=parse` to select a JUnit test category.

| Tag | Scope |
| --- | --- |
| `parse` | JSON input, query fields, and filter validation |
| `compile` | SQL generation, result metadata, and query limits |
| `schema` | YAML loading, in-memory metadata, and schema-driven SQL |
| `extension` | Custom operators, metrics, interceptors, contributors, and dialects |
| `integration` | Query compilation through the public API, shared constraints, and SQL execution on H2 via JDBC |

Run `mvn verify` to enforce the 90% minimum for both line and branch coverage across the library. JaCoCo writes the HTML report to `target/site/jacoco/index.html`. GitHub Actions verifies the SDK and all examples on Java 8 and 21. Database integration jobs use Java 21.

## Database compatibility

Select a dialect with `DslEngine.builder().schema(schema).dialect(new PostgreSqlDialect()).build()`. Built-in dialects live in `org.jsonquerydsl.compile`. The default tests run on embedded H2 2.2.224 and include its PostgreSQL, Oracle and SQL Server compatibility modes.

| Database | Dialect | Database tests | Environment prefix |
| --- | --- | --- | --- |
| H2 | `AnsiSqlDialect` (default) | `mvn verify` | None |
| MySQL 8.4 | `MySqlDialect` | `mvn -Pmysql-it verify` | `JSON_QUERY_DSL_MYSQL` |
| PostgreSQL | `PostgreSqlDialect` | `mvn -Ppostgresql-it verify` | `JSON_QUERY_DSL_POSTGRESQL` |
| Oracle 12c+ | `OracleDialect` | `mvn -Poracle-it verify` | `JSON_QUERY_DSL_ORACLE` |
| SQL Server 2012+ | `SqlServerDialect` | `mvn -Psqlserver-it verify` | `JSON_QUERY_DSL_SQLSERVER` |

Append `_URL`, `_USER` and `_PASSWORD` to the prefix to supply a test database JDBC URL and credentials. MySQL tests require temporary table privileges. The other external database tests create, populate and drop randomly named tables. Use a dedicated test database with these privileges and a tablespace quota on Oracle. The profiles add test-scoped drivers only.

The default and MySQL dialects reject `FULL JOIN`. Use the stored case for PostgreSQL and Oracle physical names. SQL Server adds `ORDER BY (SELECT NULL)` when no order is supplied. Include a unique tie-breaker in `orderBy` for stable pages. For another database, implement `SqlDialect` and use `renderPagination` to control pagination syntax and binding order.

## Aggregate metrics

Use `record_count`, `count_distinct:id`, `sum:amount`, `avg:amount`, `min:amount` or `max:amount` in `metrics`. Use a join alias for related fields, such as `sum:p.amount`. Refer to the full metric name in `having` and `orderBy`.

`sum` and `avg` accept integer and decimal fields and report `DECIMAL` results. `min` and `max` also accept strings, dates and timestamps and preserve the source field type. All four require a returnable field. See the [metric rules](docs/query-dsl.md#metrics).

## Compile a query

Save the schema as `src/main/resources/query-schema.yml` in the consuming project.

```yaml
tables:
  - name: customer
    alias: c
    fields:
      - {id: id, column: id, type: INTEGER}
      - {id: city, column: city, type: STRING}
```

Save the example as `src/main/java/QueryExample.java`.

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

For a new Java 8 project, use `maven-compiler-plugin` 3.13.0 with `maven.compiler.release` set to `8`. Run the example from the consuming project.

```sh
mvn compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=QueryExample"
```

Bind `parameters()` to the placeholders in `sql()` in list order. Use `countParameters()` with `countSql()` when executing the count query. Set `countMode` to `NONE` to omit the count query.

Use `parse` for the structured query model, `compile` for an existing `QuerySpec`, or `query` for the combined operation. Queries support projections, filters, schema-defined joins, grouping with metrics, sorting, and pagination. Applications can also supply their own `QuerySchema` implementation.

Define [relation conditions](docs/query-dsl.md#relation-conditions) once in the schema. Both `joins` and `exists` can match multiple column pairs and check fixed values, such as a soft-delete flag.

Use `SqlDialect` to adapt SQL rendering to the database and `DslEngineBuilder` to register custom operators, metrics, or compilation hooks.

## Contributing

See the [contribution guide](CONTRIBUTING.md) for branch names, pull requests and versioning.

## License

Licensed under the [Apache License 2.0](LICENSE).
