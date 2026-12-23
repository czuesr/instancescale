# instancescale-common-core

通用 Web 核心：用户上下文、登录校验、全局异常、安全响应头和请求体上限。

坐标：`io.instancescale:instancescale-common-core:1.0-SNAPSHOT`。当前基线 Spring Boot 4.1.4。

缺少参数、类型不匹配和校验失败返回 `INVALID_PARAMETER` 与 HTTP 400。方法不允许、请求体过大、不支持的 Content-Type 分别返回 `METHOD_NOT_ALLOWED`、`PAYLOAD_TOO_LARGE`、`UNSUPPORTED_MEDIA_TYPE`。非 multipart 请求体默认上限 1MB。
