# JSON Query to SQL

English | [简体中文](README.zh-CN.md)

JSON Query to SQL is a Java 8+ SDK for compiling structured JSON queries into parameterized SQL. It resolves fields and relations through a caller-provided schema. Each plan provides JDBC SQL, ordered binding parameters, result-column metadata, and an optional count query for the caller to execute.

The [query reference](docs/query-dsl.md) describes the JSON fields, schema, operators, and limits.

## Install and depend on the SDK

Run `mvn clean install` to install the SDK JAR and POM in your local Maven repository. Add the dependency below to a Maven project that uses the same local repository. Maven resolves the JSON and YAML parsers transitively.

```xml
<dependency>
    <groupId>org.jsonquerydsl</groupId>
    <artifactId>json-query-to-sql</artifactId>
    <version>0.1.0</version>
</dependency>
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

Run `mvn verify` to enforce the 90% minimum for both line and branch coverage across the library. JaCoCo writes the HTML report to `target/site/jacoco/index.html`. GitHub Actions verifies the default suite on Java 8 and 21 and runs the MySQL profile on Java 21 against MySQL 8.4.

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
                + "\"pageNum\":3,\"pageSize\":5}");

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

```text
SELECT c.id AS id FROM customer c WHERE (c.city = ?) LIMIT ? OFFSET ?
[Paris, 5, 10]
SELECT COUNT(1) FROM customer c WHERE (c.city = ?)
[Paris]
```

Bind `parameters()` to the placeholders in `sql()` in list order. Use `countParameters()` with `countSql()` when executing the count query. Set `countMode` to `NONE` to omit the count query.

Use `parse` for the structured query model, `compile` for an existing `QuerySpec`, or `query` for the combined operation. Queries support projections, filters, schema-defined joins, grouping with metrics, sorting, and pagination. Applications can also supply their own `QuerySchema` implementation.

Use `SqlDialect` to adapt SQL rendering to the database and `DslEngineBuilder` to register custom operators, metrics, or compilation hooks.

## License

Licensed under the [Apache License 2.0](LICENSE).
