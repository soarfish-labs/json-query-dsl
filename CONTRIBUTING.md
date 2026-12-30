# 贡献指南

## 分支

`main` 是默认长期分支，保持可构建、可测试。每个任务从最新的 `main` 创建短期分支。外部贡献者在自己的 Fork 中开发，向上游仓库提交 PR。

| 分支 | 用途 | 示例 |
| --- | --- | --- |
| `feat/*` | 新增功能 | `feat/field-permissions` |
| `fix/*` | 修复缺陷 | `fix/count-sql` |
| `refactor/*` | 保持行为不变的重构 | `refactor/metric-registry` |
| `docs/*` | 文档和示例 | `docs/query-examples` |
| `test/*` | 补充测试 | `test/oracle-integration` |
| `chore/*` | 依赖、构建和 CI | `chore/upgrade-jackson` |
| `release/*` | 需要独立准备发版时使用 | `release/0.2.0` |
| `maintenance/*` | 需要并行维护旧版本时使用 | `maintenance/1.x` |

旧版本维护分支从对应的发布标签创建。修复通过 PR 合入维护分支，仍适用于 `main` 的修复同步合回主线。

## 提交与 PR

1. 一个分支、一个 PR 聚焦一个任务。相关实现、测试和文档可以放在同一个 PR 中。
2. 按职责拆分提交。提交标题和 PR 标题使用 `类型: 简短说明`，例如 `feat: support field permissions`。
3. 遵循 [Java 编码规范](AGENTS.md#java-编码规范)，保持 Java 8 兼容。新增用法按场景补充到[示例目录](examples/README.md)，复用已有示例。
4. 在仓库根目录运行 `mvn verify`。涉及示例时先运行 `mvn install`，再按示例目录验证相关用例。
5. 在 PR 中说明改动目的、验证结果及兼容性影响。必需的 CI 检查通过后使用 Squash Merge，合并后删除短期分支。

## 主分支保护

- 要求通过 PR 合并，启用必需的状态检查并保持线性历史。
- 禁止直接推送、强制推送和删除 `main`。
- 默认使用 Squash Merge，启用合并后自动删除短期分支。
- 单人维护期间不强制要求其他人批准 PR。

## 版本

- 使用 `MAJOR.MINOR.PATCH`。修复缺陷递增补丁版本，兼容的新功能递增次版本。进入 1.0 后，不兼容的公共 API 或 DSL 变更递增主版本。
- `0.x` 阶段尽量保持兼容。发生不兼容变更时，在 PR 和发布说明中写明影响与迁移方法。
- 开发版本使用 `-SNAPSHOT` 后缀。正式版本通过 PR 准备，按[发布流程](docs/publishing.md)发布到 Maven Central。
- 每个正式版本对应一个 `vX.Y.Z` 标签和一份 GitHub Release。标签指向实际发布的提交，发布后不移动或复用。
