# Contributing to InstanceScale

感谢你考虑为 InstanceScale 做贡献。文档、缺陷修复、测试和功能都欢迎。

## 开发环境

- JDK 17
- Maven 3.9+
- 可选：Docker（本地 PostgreSQL / Redis / RocketMQ / MinIO / 监控看板）

```bash
mvn -B -Pall test
mvn -B -f instancescale-template/pom.xml clean test package
```

默认反应堆只包含通用技术模块。Feed 用 `-Pbusiness`，AI 用 `-Pai`，企业扩展用 `-Pextended`。

## 提交变更

1. 非平凡改动请补单元测试。
2. 新增 starter 能力时同步更新 README、对应模块 README 和配置说明。
3. 配置前缀保持 `instancescale.*`。
4. 公共 API 写清失败语义：拒绝、降级、抛错分别在什么条件下发生。
5. 不要在文档或默认配置里写未经验证的 QPS / 延迟数字。

## 代码约定

见 [CODING-STANDARD.md](CODING-STANDARD.md) 与 [DOCUMENTATION-STANDARD.md](DOCUMENTATION-STANDARD.md)。

## 行为准则

参与本项目即表示同意 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)。
