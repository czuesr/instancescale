# instancescale-model-mybatis

MyBatis-Plus 持久化底座：`BasePo`、UTC `OffsetDateTime` 读写、枚举 TypeHandler 和基础 Mapper。

坐标：`io.instancescale:instancescale-model-mybatis:1.0-SNAPSHOT`。只需要 API 模型时用 `instancescale-model-core`；需要持久化时用本模块，或门面 `instancescale-model`。

## 能力

- `BasePo`：`id`、审计字段、乐观锁 `version`、逻辑删除 `deleted`
- `UtcOffsetDateTimeTypeHandler`：`timestamp` 列按 UTC 读写
- `AbstractStringEnumTypeHandler` / `AbstractByteEnumTypeHandler`
- `InstanceScaleBaseMapper`

JDBC 会话需要 `SET TIME ZONE 'UTC'`。模板在 Hikari `connection-init-sql` 里已经设置。
