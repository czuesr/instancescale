# instancescale-model

基础模型模块，提供统一的 API 结果封装、分页请求/响应、错误码定义和基础持久化对象。

## 功能

- **`ApiResult`** — 通用 API 响应封装，包含 `code`、`message`、`data`、`success`，提供 `success()` / `error()` 静态工厂方法
- **`PageRequest` / `PageResponse`** — 通用分页请求与响应模型
- **`BaseErrorCode`** — 错误码枚举，覆盖服务异常、参数非法、鉴权失败、锁冲突、防重复等场景
- **`InstanceScaleException`** — 基础运行时异常，携带 `ErrorCode`
- **`BasePo`** — MyBatis-Plus 基础持久化对象，包含 `id`、审计字段（创建/修改时间、操作人）、乐观锁版本号、逻辑删除
- **`MultiValueMapDeserializer`** — Jackson 自定义反序列化器

## 依赖

| 依赖 | 版本 |
|------|------|
| Spring Boot | 4.1.4 |
| Java | 17 |
| MyBatis-Plus | 3.5.19 |

## 使用

```java
// 成功响应
return ApiResult.success(data);

// 错误响应
return ApiResult.error(BaseErrorCode.INVALID_PARAMETER, "参数不合法");

// 分页请求
PageRequest<User> pageReq = new PageRequest<>(1, 20);
```

## 包结构

```
com.instancescale.model
├── api/
│   ├── request/         # 请求模型（分页、ID、排序）
│   └── response/        # 响应模型（ApiResult、分页）
├── enums/               # 通用枚举
├── errorcode/           # 错误码定义
├── exception/           # 异常定义
├── jackson/             # Jackson 自定义序列化
└── po/                  # 持久化对象
```
