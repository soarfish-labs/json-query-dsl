# MyBatis SQL Provider 示例

用 MyBatis 的 `@SelectProvider` 按城市统计活跃客户，筛选至少有两名活跃客户的城市，再按城市名升序分页。示例使用 JDK 8+ 和 Maven，每次运行都在 H2 内存数据库中创建数据。

## 运行

在仓库根目录安装当前 SDK 并运行示例。

```sh
mvn install
mvn -f examples/mybatis-provider/pom.xml compile exec:java
```

默认每页一组。第二页的 Shanghai 有 3 名活跃客户，分页前共有 2 个符合条件的城市。

```text
Rows: [{CITY=Shanghai, RECORD_COUNT=3}]
Total: 2
```

把 [query.json](src/main/resources/query.json) 中的 `pageNum` 改为 `1`，重新运行第二条命令即可看到 Beijing 的 2 名活跃客户，`Total` 仍为 2。可用字段由 [query-schema.yml](src/main/resources/query-schema.yml) 指定。

## 调用 Mapper

[CustomerMapper](src/main/java/org/jsonquerydsl/examples/mybatis/MyBatisProviderDemo.java) 的两个方法都接受同一份 JSON 字符串。

```java
CustomerMapper mapper = session.getMapper(CustomerMapper.class);
List<Map<String, Object>> rows = mapper.selectRows(query);
long total = mapper.selectCount(query);
```

将 `countMode` 设为 `NONE` 时只调用 `selectRows`。此时调用 `selectCount` 会报错。

## 参数绑定

Mapper 使用 `@Param("dsl")` 传入 JSON 查询。[QueryPlanProvider](src/main/java/org/jsonquerydsl/examples/mybatis/QueryPlanProvider.java) 每次编译创建一个计数器，供自定义 `OperatorRenderer` 和 `SqlDialect.renderPagination` 共用。两个扩展通过 `CompileContext.bind()` 记录参数，并返回带索引的 `#{params[n]}` 占位符。

Provider 将当前语句对应的参数列表以 `params` 为键放入 Mapper 的参数映射，再返回该语句供 MyBatis 执行。数据查询使用 `SqlPlan.parameters()`，计数查询使用 `SqlPlan.countParameters()`。

| 语句 | 占位符对应的值 | 参数来源 |
| --- | --- | --- |
| 数据查询 | `[ACTIVE, 2, 1, 1]` | 状态、最少客户数、每页条数、偏移量 |
| 计数查询 | `[ACTIVE, 2]` | 状态、最少客户数 |

示例的比较运算符渲染器只支持 `eq` 和 `gte`。扩展其他运算符时，对每个值调用 `bind`，避免把值拼入 SQL。

## 测试

使用默认的 `query.json` 运行以下命令。测试覆盖分页和分组计数、参数绑定顺序、含引号和问号的取值、禁用计数和不支持的运算符。

```sh
mvn -f examples/mybatis-provider/pom.xml verify
```
