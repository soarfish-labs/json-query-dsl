# 示例目录

| 要做什么 | 示例项目 | 从哪里看起 |
| --- | --- | --- |
| 编写查询或扩展引擎 | [Core](core/README.md) | [DSL 样例](core/README.md#dsl) · [Java 链式查询](core/README.md#java-链式查询) · [Java 扩展](core/README.md#java-扩展) |
| 用 MyBatis 执行分组分页 | [MyBatis Provider](mybatis-provider/README.md) | 用 `@SelectProvider` 绑定参数，统计符合条件的分组数 |
| 用 HTTP 接收查询 | [Spring Boot](spring-boot/README.md) | 用 `POST /query` 接收 JSON，通过 `JdbcTemplate` 查询明细和总数 |
