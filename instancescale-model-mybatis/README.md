# instancescale-model-mybatis

MyBatis-Plus 持久化底座：`BasePo`、UTC `OffsetDateTime` 读写、枚举 TypeHandler 和基础 Mapper。

坐标：`io.instancescale:instancescale-model-mybatis:1.0-SNAPSHOT`。只需要 API 模型时用 `instancescale-model-core`；需要持久化时用本模块，或门面 `instancescale-model`。

## 能力

- `BasePo`：`id`、审计字段、乐观锁 `version`、逻辑删除 `deleted`
- `UtcOffsetDateTimeTypeHandler`：`timestamp` 和 `timestamptz` 列按 UTC 读写
- `AbstractStringEnumTypeHandler` / `AbstractByteEnumTypeHandler`
- `InstanceScaleBaseMapper`

`timestamp` 列存 UTC 墙钟。`timestamptz` 列按瞬时写入 UTC。映射未声明 `jdbcType` 时，处理器根据参数类型区分这两种列。`UtcOffsetDateTimePostgresTest` 会在本机 PostgreSQL 可用时，于非 UTC 会话时区下分别读写这两类列；CI 的框架单测阶段如果连不上数据库，这条测试会跳过。模板仍在 Hikari `connection-init-sql` 里执行 `SET TIME ZONE 'UTC'`，供其它 SQL 使用。
