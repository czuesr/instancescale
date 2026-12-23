# instancescale-trace

请求追踪。为入站请求生成或透传 TraceId，写入响应头 `X-Trace-Id`，并提供 `TraceContext.currentTraceId()`。

坐标：`io.instancescale:instancescale-trace:1.0-SNAPSHOT`。

入站 TraceId 会限制字符集和长度。WebFlux 使用 `TraceWebFilter`。
