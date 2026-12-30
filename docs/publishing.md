# 发布到 Maven Central

只发布根目录的 SDK。[示例项目](../examples/README.md)在 CI 中单独验证。

## 发布准备

1. 在 [Central Portal](https://central.sonatype.com/publishing/namespaces) 确认账号有权发布根 POM 的 `groupId`。[命名空间验证](https://central.sonatype.org/register/namespace/)支持域名和 GitHub 账号。
2. 通过 PR 将正式版本合入 `main`。确认版本未发布，且不带 `-SNAPSHOT` 后缀。同步核对根 POM、各示例的 SDK 依赖和中英文 README 中的坐标。
3. 生成 [Portal Token](https://central.sonatype.com/usertoken)，准备受口令保护的 [OpenPGP 签名密钥](https://central.sonatype.org/publish/requirements/gpg/)。将公钥上传到 Central 支持的公钥服务器，并按指纹确认能获取公钥。
4. 在仓库的 [Actions Secrets](https://github.com/soarfishlabs/json-query-to-sql/settings/secrets/actions) 配置以下四项。私钥和口令不得写入源码、POM 或构建日志。

| Secret | 内容 |
| --- | --- |
| `CENTRAL_USERNAME` | Portal Token 的用户名 |
| `CENTRAL_PASSWORD` | Portal Token 的密码 |
| `MAVEN_GPG_KEY` | ASCII Armor 格式的完整签名私钥 |
| `MAVEN_GPG_PASSPHRASE` | 签名私钥的口令 |

## 本地验证

使用 JDK 21 和 Maven 3.9.2 或更高版本。通过环境变量提供 `MAVEN_GPG_KEY` 和 `MAVEN_GPG_PASSPHRASE`。在仓库根目录执行以下命令，只生成发布包。

```sh
mvn -Pcentral -DskipUpload=true clean deploy
```

检查 `target/central-publishing/central-bundle.zip` 中的 POM、SDK JAR、源码 JAR、Javadoc JAR 以及各文件的签名和校验和。

## 正式发布

1. 打开 [Maven CI](https://github.com/soarfishlabs/json-query-to-sql/actions/workflows/maven.yml)，选择 **Run workflow** 和 `main` 分支。
2. 在 `publish_version` 中填写根 POM 的完整版本。留空时只做验证。
3. Java 8、Java 21、MySQL、PostgreSQL 和 Oracle 检查全部通过后，发布任务会校验版本、签名、上传并等待 Central 确认发布。SQL Server 检查启用时也须通过。
4. 在 [Deployments](https://central.sonatype.com/publishing/deployments) 核对状态，并用空的本地 Maven 仓库验证示例能直接解析该版本。发布后同一坐标和版本不能覆盖。

如果上传后任务超时，先检查 Deployments 中已有的记录，再决定是否重试。

## 发布归档

1. 确认 Central 发布成功后，从本次 Maven CI 运行记录中取得发布提交的完整 SHA。
2. 在该提交上创建 `vX.Y.Z` 标签，使用对应标签创建 GitHub Release，说明新增功能、修复和兼容性影响。推送标签仅触发验证。
3. 通过 PR 将根 POM 和各示例的 SDK 依赖切换到下一开发版本 `X.Y.Z-SNAPSHOT`。README 的安装坐标保留最新正式版。

## SQL Server 集成测试

确认接受 [SQL Server 2022 Developer 容器许可条款](https://learn.microsoft.com/en-us/sql/linux/install-upgrade/quickstart-install-docker?view=sql-server-ver16) 后，可将仓库的 Actions 变量 `ACCEPT_SQLSERVER_EULA` 设为 `Y`。未设置时 CI 跳过该数据库任务。
