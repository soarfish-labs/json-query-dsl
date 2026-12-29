# MyBatis SQL Provider 示例

示例使用 MyBatis 的 `@SelectProvider` 执行由 JSON 查询生成的数据 SQL 和计数 SQL。它使用 H2 内存数据库，启动时创建示例数据。

## 运行

在仓库根目录执行以下命令。第一条命令将 SDK 安装到本地 Maven 仓库，第二条编译并运行独立示例。

```sh
mvn install
mvn -f examples/mybatis-provider/pom.xml compile exec:java
```

示例按城市分组统计。每页一组，第二页返回 Shanghai，计数为 3。计数查询返回分页前匹配的 2 个分组。

## 参数绑定

Mapper 使用 `@Param("dsl")` 传入 JSON 查询。Provider 每次编译创建一个计数器，供自定义 `OperatorRenderer` 和 `SqlDialect.renderPagination` 共用。两个扩展通过 `CompileContext.bind()` 记录参数，并返回带索引的 `#{params[n]}` 占位符。

Provider 将当前语句对应的参数列表以 `params` 为键放入 Mapper 的参数映射，再返回该语句供 MyBatis 执行。数据查询使用 `SqlPlan.parameters()`，计数查询使用 `SqlPlan.countParameters()`。

示例中的自定义比较运算符渲染器支持 `eq` 和 `gte`。
