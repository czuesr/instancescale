# instancescale-parameterValid

参数校验模块，提供两层校验体系：Controller 层的 Jakarta Bean Validation 和 Persistence 层的 `@NotNullField` 兜底校验。

## 功能

| 体系 | 注解 | 触发时机 | 校验对象 | 拦截点 |
|------|------|----------|----------|--------|
| **Jakarta Validation** | `@ParameterValidation`（方法）+ `jakarta.validation` 注解（字段） | Controller 层收到请求 | DTO | `@ParameterValidation` 标记的方法 |
| **@NotNullField** | `@NotNullField`（PO 字段） | MyBatis-Plus Mapper 执行前 | PO | `BaseMapper.insert()` / `update*()` |

## 依赖

| 依赖 | 版本 |
|------|------|
| Spring Boot | 4.1.4 |
| Java | 17 |
| Jakarta Validation | 由 Boot BOM 管理 |
| instancescale-model | 1.0-SNAPSHOT |

## 使用

### 1. Controller 层 — Jakarta Validation

方法上标记 `@ParameterValidation`，DTO 字段使用 `jakarta.validation.constraints` 注解：

```java
@RestController
@RequestMapping("/api")
public class UserApiController implements UserApi {

    @Override
    @PostMapping("/add")
    @ParameterValidation
    public ApiResult<IdResDto> add(@RequestBody UserApiReqDTO req) {
        Long id = userApiService.add(req);
        return ApiResult.success(IdResDto.of(id));
    }
}
```

```java
@Data
public class UserApiReqDTO {
    @NotNull(message = "手机号不能为空")
    private String phone;

    @NotBlank(message = "用户账号不能为空")
    private String userNo;
}
```

### 2. Persistence 层 — @NotNullField 兜底

PO 字段标记 `@NotNullField`，在 MyBatis-Plus Mapper 执行 `insert()` / `update()` 前自动校验：

```java
@TableField(value = "status", typeHandler = UserStatusEnumTypeHandler.class)
@NotNullField(message = "用户状态不能为null")
private UserStatusEnum status;
```

## 执行流程

```
HTTP 请求
  │
  ▼
Controller (@ParameterValidation 拦截)
  │
  │  validator.validate(req)
  │  → 检查 jakarta.validation.constraints 注解
  │  → @NotNull, @NotBlank, @Size, @Pattern ...
  │  → 失败: InstanceScaleException(INVALID_PARAMETER, message)
  │
  ▼ (校验通过)
Service → build(req) → UserPo → DomainService → UserPoService
  │
  ▼
UserDao.save(po) → BaseMapper.insert(po)
  │
  │  @NotNullFieldAspect 拦截 (insert/update 点切面)
  │  → 检查 po 中所有 @NotNullField 字段
  │  → 失败: InstanceScaleException(INVALID_PARAMETER, message)
  │
  ▼ (校验通过)
INSERT INTO template_user (...)
```

## 设计原则

1. **Controller 校验是主防线** — 在入口尽早拒绝无效数据，返回清晰的错误消息
2. **@NotNullField 是兜底线** — 防止绕过 Controller 的直接调用或 `build()` 遗漏字段
3. **数据库是最终防线** — `NOT NULL DEFAULT` 约束兜底

## 自动配置

通过 Spring Boot 3/4 `AutoConfiguration.imports` 自动注册：

```
META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
  └── com.instancescale.parametervalid.config.ValidatorConfig
```

`ValidatorConfig` 注册两个 Bean：

| Bean | 条件 |
|------|------|
| `ParameterValidationAspect` | `@ConditionalOnMissingBean` |
| `NotNullFieldAspect` | `@ConditionalOnMissingBean` |

外部项目添加依赖即可使用，无需手动配置。

## 包结构

```
com.instancescale.parametervalid
├── annotation/
│   ├── ParameterValidation.java      # Controller 层校验触发注解
│   └── NotNullField.java             # PO 字段非空校验注解
├── aspect/
│   ├── ParameterValidationAspect.java  # Jakarta Bean Validation 切面
│   └── NotNullFieldAspect.java         # @NotNullField 兜底校验切面
└── config/
    └── ValidatorConfig.java            # Spring Boot 自动配置
```
