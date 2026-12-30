# Query DSL reference

## Query fields

Pass one JSON object to `DslEngine.query`. The default parser rejects unknown keys, duplicate JSON keys, and trailing JSON values. Use the names and field IDs registered in the query schema.

| Key | Value and default |
| --- | --- |
| `table` | Required table name from the schema. |
| `select` | Array of field IDs for a row query. Omit it or pass an empty array to return all returnable fields of the root table. A query with `metrics` requires `select` to be empty or omitted. |
| `joins` | Array of join objects. Each object requires `relation` and accepts optional `alias`, `from`, and `type` fields. |
| `where` | Condition tree applied before grouping. |
| `groupBy` | Array of field IDs to group by. A non-empty list requires `metrics`. |
| `metrics` | Array of aggregate metric names. A non-empty list projects the grouping fields and metrics. |
| `having` | Condition tree on grouping fields or selected metrics, applied after aggregation. Requires at least one metric. |
| `orderBy` | Array of field or metric names. Aggregate queries can sort by grouping fields and selected metrics. Use `"city DESC"` or `{"field":"city","direction":"DESC"}` for descending order. Direction defaults to `ASC`. |
| `pageNum` | Positive integer page number. Defaults to `1`. |
| `pageSize` | Positive integer page size. Defaults to `20`. |
| `countMode` | `EXACT` counts matching result rows before pagination, including groups that pass `having`. `NONE` returns `null` from `SqlPlan.countSql()` and an empty list from `countParameters()`. The default is `EXACT`. |

Set `orderBy` with a unique tie-breaker when you need consistent pages.

## Java query builder

Use `QueryBuilder.from(table)` to build a `QuerySpec` directly. The [runnable Java example](../examples/core/src/test/java/org/jsonquerydsl/examples/DslTest.java#L47) pages through a left join. The following query finds cities with at least two customers. With the [example data](../examples/core/src/test/resources/dsl/data.sql), it returns Shanghai with a count of 2.

```java
import org.jsonquerydsl.QueryBuilder;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlPlan;

import static org.jsonquerydsl.Conditions.gte;
import static org.jsonquerydsl.Conditions.isNotNull;

String count = "record_count";
QuerySpec query = QueryBuilder.from("customer")
        .where(isNotNull("city"))
        .groupBy("city")
        .metrics(count)
        .having(gte(count, 2))
        .orderByDesc(count)
        .orderByAsc("city")
        .page(1, 20)
        .build();
SqlPlan plan = engine.compile(query);
```

- Calls to `select`, `groupBy`, `metrics`, `orderByAsc` and `orderByDesc` append entries in order. Repeated `where` or `having` calls combine with `AND`. Use `Conditions.or` to group alternatives.
- `Conditions` provides `eq`, `neq`, `gt`, `gte`, `lt`, `lte`, `like`, `in`, `notIn`, `between`, `isNull`, `isNotNull`, `and`, `or`, `not` and `exists`. Pass a collection or individual values to `in` and `notIn`. Custom operators can supply a `FilterNode` directly.
- `join(relation)` uses the schema's default join type. `leftJoin`, `innerJoin`, `rightJoin` and `fullJoin` take a relation and an optional alias. For an earlier join aliased as `p`, use `join("refunds", "r", "p", JoinType.INNER)` with `org.jsonquerydsl.schema.JoinType`.
- `page(number, size)` takes positive integers and replaces the previous page. Use `withoutCount()` to skip the count query.
- `build()` checks the structure and returns independent lists and condition trees. Bound Java objects retain their original types and references. `engine.compile(query)` applies the engine's list limits, schema, dialect and compilation extensions. JSON parsing hooks and scalar coercion do not run.

## Joins

- Set `relation` to a relation ID from the schema. The schema defines the [matching conditions](#relation-conditions) for both joins and `exists`.
- Use `relation.fieldId` to reference a joined field when `alias` is omitted or `null`. Set `alias` to use a different query reference such as `p.amount`. Each join reference must be unique within the query and must differ from `root` and the root table alias.
- Set `from` to `root`, the root table alias, or the reference of an earlier join. The source must match the relation's `fromTable`. A missing `from` defaults to `root`. An unknown reference fails compilation.
- Set `type` to `LEFT`, `INNER`, `RIGHT`, or `FULL` where the database supports it. The default dialect and `MySqlDialect` reject `FULL` during compilation. The JSON default is `LEFT`.

Result column labels retain the field references used in the query. When `select` is omitted, the projection uses each returnable field's logical ID. Labels must be unique without regard to case.

If a field reference contains dots, the longest matching table or join reference takes precedence. When no reference matches, the compiler looks up the full field ID on the current query's root table.

```json
{
  "table": "customer",
  "joins": [{"relation": "customer_purchases"}],
  "select": ["customer_purchases.amount"]
}
```

## SQL table naming

Configure SQL table aliases with `DslEngineBuilder.tableNaming(...)`. Both modes use the same relation IDs and field references in DSL queries.

| Configuration | SQL table references |
| --- | --- |
| `SqlTableNaming.GENERATED` | Default. The root uses its schema alias, with its table name as the fallback. The compiler numbers JOIN and EXISTS table aliases in query order. |
| `SqlTableNaming.provided(provider)` | The application's provider supplies a simple SQL identifier for each table instance. It receives the table metadata, the relation when present, and a suggested name. |

When supplying business aliases, return distinct names for table instances in the same query scope. A correlated `EXISTS` also requires distinct aliases for its source and inner table.

The default dialect preserves bare physical identifiers that H2 accepts. It quotes reserved words and other names that require delimiters, including a qualified table name used as the fallback alias.

```java
DslEngine engine = DslEngine.builder()
        .schema(schema)
        .tableNaming(SqlTableNaming.provided((table, relation, suggested) ->
                relation == null ? "customer_root" : "purchase_" + suggested))
        .build();
```

## Conditions and operators

| Node `type` | Properties |
| --- | --- |
| `compare` | `field`, `op`, and the operand required by the operator. |
| `and`, `or` | `items`, a non-empty array of condition nodes. |
| `not` | `item`, a single condition node. |
| `exists` | `relation` and an optional `where` on fields of the related table. Use it in row filters, including nested conditions. |

Use the same condition shapes when constructing a `QuerySpec` or supplying a `PredicateContributor`. Omit optional conditions or return an empty list from the contributor when no additional filter applies.

The compiler groups predicates returned by a `ClauseContributor` before combining them with other filters. A null or blank contribution discards the parameters bound by that contribution. The compiler also groups predicates from custom operator renderers when combining them in the condition tree.

| Operators | Operand |
| --- | --- |
| `eq`, `neq`, `gt`, `gte`, `lt`, `lte`, `like` | `value`, a string or number. For `like`, include any `%` and `_` wildcards in the value. |
| `in`, `not_in` | `values`, an array of 1 to 200 strings or numbers. |
| `between` | `values` containing exactly two inclusive bounds in lower-to-upper order. |
| `is_null`, `is_not_null` | Use `field` and `op` alone. |

## Metrics

Use lowercase metric names. Field IDs can refer to the root table or a join, such as `sum:p.amount` for the join alias `p`.

| Metric | Accepted field types | Result |
| --- | --- | --- |
| `record_count` | No field | Number of rows |
| `count_distinct:<fieldId>` | Any | Number of distinct non-null values |
| `sum:<fieldId>` | `INTEGER`, `DECIMAL` | Sum, reported as `DECIMAL` |
| `avg:<fieldId>` | `INTEGER`, `DECIMAL` | Average, reported as `DECIMAL` |
| `min:<fieldId>`, `max:<fieldId>` | `INTEGER`, `DECIMAL`, `STRING`, `DATE`, `TIMESTAMP` | Minimum or maximum, with the source field's type |

The compiler checks the source field type and requires a returnable field for `sum`, `avg`, `min`, and `max`. These functions ignore null inputs and return SQL `NULL` when no non-null input is available. Types in `SqlPlan.columns()` are logical types. The database and JDBC driver determine the concrete numeric precision and Java value type.

When `groupBy` is empty, the metrics aggregate the filtered rows into one result row before any `having` filter. For a grouped query, the count statement counts the groups remaining after `having` and before pagination.

Use the complete metric name in `having` and `orderBy`.

Type checks apply to the metric's source field. The default parser keeps JSON strings as strings, including dates. For a typed date comparison, set a `java.sql.Date` or `java.sql.Timestamp` value in a `QuerySpec` and compile it. For example, to filter groups by the earliest date, use the following code with a `DATE` field named `joined`.

```java
QuerySpec spec = engine.parse("{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"min:joined\"]}");
spec.setHaving(FilterNode.compare("min:joined", new FilterOperator("gt", OperatorArity.SCALAR),
        java.sql.Date.valueOf("2023-01-01")));
SqlPlan plan = engine.compile(spec);
```

Built-in metrics are registered first. Use distinct names for custom metrics. The default `MetricFunction.resultType` is `DECIMAL`. Override the two-argument overload to derive a result type from `ColumnResolver.fieldSchema(fieldId)`.

```json
{
  "table": "customer",
  "groupBy": ["city"],
  "metrics": ["record_count", "avg:age", "min:age", "max:age"],
  "having": {"type": "compare", "field": "avg:age", "op": "gt", "value": 18},
  "orderBy": ["avg:age DESC", "city"]
}
```

## YAML schema

- List tables under `tables`. Each table supplies a physical `name`, an optional SQL `alias` that defaults to the name, and a `fields` array.
- Define each field with a logical `id`, a physical `column`, and a `type`. Types are `STRING`, `INTEGER`, `DECIMAL`, `DATE`, `TIMESTAMP`, and `BOOLEAN`.
- Use `queryable: false` to exclude a field from direct row filters, grouping, and sorting. Use `returnable: false` to exclude it from projections, grouping, and `sum`, `avg`, `min`, and `max`. Both flags default to `true`. Neither flag restricts the source of `count_distinct` or a custom metric by default.
- List relations under `relations`. Each relation supplies `id`, `fromTable`, `toTable` and matching conditions. Optional `cardinality` defaults to `ONE_TO_MANY` and also accepts `ONE_TO_ONE` and `MANY_TO_ONE`. Optional `defaultJoin` defaults to `LEFT` and applies when a programmatic join leaves its type unset.
- Use the supported YAML keys and collection shapes. The loader rejects unknown keys, duplicate mapping keys, and invalid value types.
- Use unique table names, field IDs within each table, and relation IDs. A relation's `fromTable` and `toTable` must name tables declared in the same schema.

Use schema mappings and compiler extensions configured by the application. Treat DSL access as a capability for trusted callers and enforce data access policies in the application.

### Relation conditions

For a single column pair, set `fromColumn` and `toColumn` directly on the relation. For multiple conditions, replace that pair with an `on` list. The [example schema](../examples/core/src/test/resources/dsl/schema.yml) uses both forms.

```yaml
relations:
  - id: purchases
    fromTable: customer
    toTable: purchase
    on:
      - {fromColumn: id, toColumn: customer_id}
      - {fromColumn: tenant_id, toColumn: tenant_id}
      - {toColumn: deleted, op: eq, value: 0}
```

The [LEFT JOIN query](../examples/core/src/test/resources/dsl/join/left.json) matches purchases by customer ID and tenant ID, with `deleted = ?` bound to `0`. Customers without a matching purchase remain in the result. The same rules apply inside [`exists`](../examples/core/src/test/resources/dsl/filter/exists.json). Direct queries on `purchase` bypass this relation. A `RIGHT` or `FULL` join can return unmatched target rows.

- Use physical column names. Include at least one `fromColumn` and `toColumn` pair.
- To compare a target column with a fixed value, supply `toColumn` and a string, number or boolean `value`. Quote YAML strings such as `"on"` to preserve their type.
- Conditions use equality (`op: eq`, optional) and combine with `AND` in declaration order. The query JSON selects the relation by ID.

The equivalent Java definition uses the list constructor.

```java
RelationSchema purchases = new InMemoryRelationSchema("purchases", "customer", "purchase", Arrays.asList(
        RelationCondition.columns("id", "customer_id"),
        RelationCondition.columns("tenant_id", "tenant_id"),
        RelationCondition.fixed("deleted", 0)
), Cardinality.ONE_TO_MANY, JoinType.LEFT);
```

Use `RelationSchema.on()` to read every condition. Existing implementations inherit a single pair from `fromColumn()` and `toColumn()`. For a composite `InMemoryRelationSchema`, those accessors return the first column pair.

A custom `OperatorRenderer` that handles `eq` also renders fixed values. Use the qualified column passed to `render` and bind `node.value()` through the context. For these conditions, `node.field()` holds the physical `toColumn` name.

## Limits and binding

### Query list limits

| Query field | Default maximum entries |
| --- | --- |
| `select` | 30 |
| `metrics` | 10 |
| `groupBy` | 10 |
| `orderBy` | 10 |

Set query list limits per engine. Each limit keeps its default unless you override it.

```java
import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.QueryLimits;

QueryLimits limits = QueryLimits.defaults()
        .withMaxSelectFields(20)
        .withMaxMetrics(6)
        .withMaxGroupBy(4)
        .withMaxOrderBy(6);
DslEngine engine = DslEngine.builder()
        .schema(schema)
        .queryLimits(limits)
        .build();
```

The engine checks these limits when parsing JSON text or a `Map<String, Object>` and when compiling a `QuerySpec`. Set a limit to zero to disallow explicit entries in that list. For row queries, omitting `select` or passing an empty list still projects all returnable fields of the root table.

### Fixed limits

| Limit | Behavior |
| --- | --- |
| JSON length | At most 32,768 characters. |
| Joins | At most 4 per query. |
| Condition depth | At most 8 levels, including conditions nested in `exists`. |
| Bound values | At most 1,000 parameters in the main plan, including the page size and offset. |
| Page size and number | Capped at 200 rows per page and page number 100,000. The plan reports the effective page and any page-size truncation through `pageNote()`. |
| Page offset | An offset above 100,000 is rejected. |

Use `PreparedStatement.setObject(i + 1, parameters.get(i))` for each parameter in order. Bind `plan.parameters()` to `plan.sql()` and `plan.countParameters()` to `plan.countSql()` when the latter is present. Both statements bind fixed `JOIN` values before `WHERE` and `HAVING` values. Only the data query binds pagination parameters.

## SQL dialects

Pass a dialect from `org.jsonquerydsl.compile` to the builder, for example `DslEngine.builder().schema(schema).dialect(new PostgreSqlDialect()).build()`.

| Dialect | Identifier quoting | Pagination parameters in order | FULL JOIN |
| --- | --- | --- | --- |
| `AnsiSqlDialect` (default, H2) | Double quotes when needed | Page size, offset | No |
| `MySqlDialect` | Backticks | Page size, offset | No |
| `PostgreSqlDialect` | Double quotes | Page size, offset | Yes |
| `OracleDialect` (12c+) | Double quotes | Offset, page size | Yes |
| `SqlServerDialect` (2012+) | Brackets | Offset, page size | Yes |

Supply physical names without SQL delimiters. Use the stored case for PostgreSQL and Oracle. Tables created without quotes usually have lowercase names on PostgreSQL and uppercase names on Oracle. Qualify a table as `schema.table`.

The complete metric name becomes the SQL column alias. Keep field IDs and join aliases short enough that names such as `sum:p.amount` fit the target database's identifier length limit.

Oracle and SQL Server use `OFFSET ? ROWS FETCH NEXT ? ROWS ONLY`. SQL Server requires ordering for this syntax. When `orderBy` is empty the compiler uses `ORDER BY (SELECT NULL)`, which leaves the row order unspecified. Supply a unique sort key for stable paging. The SQL Server dialect casts integer inputs to `DECIMAL(38, 0)` before `AVG` and `SUM` so averages can retain fractions and sums use a wider range.
