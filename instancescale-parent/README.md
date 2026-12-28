# instancescale-parent

InstanceScale 的 BOM 与共享 Maven 配置。坐标：`io.instancescale:instancescale-parent:1.0-SNAPSHOT`。

业务服务如果不用根 POM，可以先导入这个 parent，再按需声明模块，不必重复写框架版本。若项目已经有自己的 parent，也可以把 `instancescale-parent` 作为 BOM 导入，并且写在 Spring Cloud BOM 之前。内部模块版本由 parent 里的 `instancescale.version` 固定，不会跟随消费方自己的 `project.version`。当前构建基线是 Spring Boot 4.1.4、Spring Cloud 2025.1.6、JDK 17。使用前需要先在本仓库执行 `mvn -B -Pall install`。

```xml
<parent>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-parent</artifactId>
    <version>1.0-SNAPSHOT</version>
</parent>
```

默认反应堆只构建通用技术模块。Feed 用 `-Pbusiness`，AI 用 `-Pai`，企业扩展用 `-Pextended`，全量用 `-Pall`。
