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

The [query reference](docs/query-dsl.md) describes the JSON fields, schema, operators, and limits.

## Add the SDK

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

Both examples use the SDK from Maven Central and load sample data into an in-memory H2 database. To try local SDK changes, run `mvn install` at the repository root first.

| Example | What it demonstrates | Run from the repository root |
| --- | --- | --- |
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

Run `mvn verify` to enforce the 90% minimum for both line and branch coverage across the library. JaCoCo writes the HTML report to `target/site/jacoco/index.html`. GitHub Actions verifies the SDK and both examples on Java 8 and 21 and runs the MySQL profile on Java 21 against MySQL 8.4.

## Database compatibility

The default dialect is verified against H2 2.2.224 in embedded mode and rejects `FULL` joins during compilation. The JDBC suite executes both SQL statements for filtered pages, joined projections, grouped queries with `HAVING` and `count_distinct`, and aggregates without grouping.

For MySQL 8.4, select `org.jsonquerydsl.compile.MySqlDialect` with `DslEngine.builder().schema(schema).dialect(new MySqlDialect()).build()`. The dialect quotes identifiers with backticks and rejects `FULL` joins during compilation.

Run `mvn -Pmysql-it verify` to include MySQL JDBC regressions. Set `JSON_QUERY_DSL_MYSQL_URL` to a JDBC URL that selects a database, and set `JSON_QUERY_DSL_MYSQL_USER` and `JSON_QUERY_DSL_MYSQL_PASSWORD` for an account that can create temporary tables there.

For another database, supply a `SqlDialect` suited to its syntax and verify both generated statements through JDBC. Use `renderPagination` to emit the pagination clause and bind its arguments in the order the database expects.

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

Use `SqlDialect` to adapt SQL rendering to the database and `DslEngineBuilder` to register custom operators, metrics, or compilation hooks.

## License

Licensed under the [Apache License 2.0](LICENSE).
