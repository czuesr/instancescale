# 发布到 Maven Central

本地使用不需要这一步。`mvn -Pall install` 之后，业务项目就能引用 `1.0-SNAPSHOT`。

正式发布走 [Central Publisher Portal](https://central.sonatype.com)。仓库已经准备好源码包、Javadoc、GPG 签名和 `central-publishing-maven-plugin`。`instancescale-model`、`instancescale-common`、`instancescale-boot-starter` 是聚合门面，各自带有一个公开类型，用来生成 sources 和 javadoc。真正上传前，还要完成账号和命名空间验证。

## 发布前必须由维护者完成

1. 注册 [central.sonatype.com](https://central.sonatype.com)，生成 User Token。用 GitHub 登录时，Portal 通常会自动授予 `io.github.<username>`，例如 `io.github.czuesr`。
2. 验证命名空间。当前坐标是 `io.instancescale`。Central 要求证明你拥有对应域名。`instancescale.io` 目前没有解析记录，所以这一步还做不了。可选做法：
   - 注册并控制 `instancescale.io`。在 Portal 添加命名空间 `io.instancescale`，把验证密钥写成该域名的 DNS TXT 记录，确认解析后再点验证；或
   - 改用已自动验证的 GitHub 命名空间 `io.github.czuesr`。这会改掉现有 `groupId`，需要单独决定。
3. 生成 GPG 密钥，并把公钥发到 `keyserver.ubuntu.com` 或 `keys.openpgp.org`。本机发布时 Maven 要能调用 `gpg`。
4. 在本机 `~/.m2/settings.xml` 写入 token，不要提交到仓库：

```xml
<settings>
  <servers>
    <server>
      <id>central</id>
      <username><!-- token username --></username>
      <password><!-- token password --></password>
    </server>
  </servers>
</settings>
```

5. 把版本从 `1.0-SNAPSHOT` 改成发布版本，例如 `1.0.0`。同时改 `instancescale-parent` 里的 `instancescale.version`，内部模块版本跟这个属性走。Central 不接受 `-SNAPSHOT`。模板版本可以继续单独编号，但模板本身不发布。

## 构建并上传

```bash
mvn -B -Pall -Pcentral -DskipTests deploy
```

`autoPublish` 默认关闭。上传并通过校验后，到 Portal 的 Deployments 页面确认发布。根聚合 POM `instancescale-framework` 设置了 `maven.deploy.skip`，不会上传。`instancescale-template` 是示例工程，单独构建，也不发布。

发布后，用户可以直接依赖：

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

在命名空间验证完成之前，不要执行 `deploy`。
