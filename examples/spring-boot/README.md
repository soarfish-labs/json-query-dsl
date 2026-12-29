# Spring Boot 查询接口

用 `POST /query` 查询 H2 内存中的客户数据。示例使用 Java 8、Spring Boot 2.7.18 和 `JdbcTemplate`，只监听 `127.0.0.1`。每次启动都会重新建表并写入四条记录。

## 启动

在仓库根目录将 SDK 安装到本地 Maven 仓库，再启动服务。

```sh
mvn install
mvn -f examples/spring-boot/pom.xml spring-boot:run
```

## 查询第二页

在另一个终端的仓库根目录发送[示例请求](src/test/resources/page.json)。Windows PowerShell 中请使用 `curl.exe`。

```sh
curl -H "Content-Type: application/json" --data-binary "@examples/spring-boot/src/test/resources/page.json" http://127.0.0.1:8080/query
```

请求筛选状态为 `ACTIVE` 的客户，按唯一的 `id` 排序，每页两条。

```json
{
  "table": "customer",
  "select": ["id", "displayName", "city"],
  "where": {"type": "compare", "field": "status", "op": "eq", "value": "ACTIVE"},
  "orderBy": ["id"],
  "pageNum": 2,
  "pageSize": 2
}
```

共有三条记录匹配，第二页返回最后一条。

```json
{
  "rows": [{"id": 4, "displayName": "O'Brien", "city": "Shanghai"}],
  "pageNum": 2,
  "pageSize": 2,
  "total": 3
}
```

在请求中加入 `"countMode": "NONE"` 可跳过计数查询，响应中会省略 `total`。

## 接入要点

- [查询 schema](src/main/resources/query-schema.yml) 定义可用表和字段。请求中使用逻辑字段 `displayName`，直接使用数据库列名 `display_name` 会收到 HTTP 400。
- [控制器](src/main/java/org/jsonquerydsl/examples/springboot/QueryController.java) 将原始 JSON 传给 `DslEngine.query`，保留 SDK 对重复键等错误的校验。查询校验失败时返回 HTTP 400 和 `{"error":"Invalid query"}`。
- 数据 SQL 绑定 `plan.parameters()`，计数 SQL 绑定 `plan.countParameters()`。按 `plan.columns()` 中的名称构造响应，保留字段大小写。
- 该示例仅供本机演示。接入业务系统时应使用受支持的框架版本，在服务端执行身份认证、数据授权和资源限制。

## 测试

在仓库根目录运行 MockMvc 测试，验证分页和总数、含单引号的参数、跳过计数和非法输入。

```sh
mvn -f examples/spring-boot/pom.xml verify
```
