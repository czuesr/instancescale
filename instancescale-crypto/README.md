# instancescale-crypto

AES-GCM、RSA、摘要和 HMAC 工具。坐标：`io.instancescale:instancescale-crypto:1.0-SNAPSHOT`。

模板用它加密手机号和邮箱：库存 AES 密文，查询走 HMAC。生产环境必须设置自己的 `TEMPLATE_FIELD_KEY`，可用 `openssl rand -base64 32` 生成。本地演示密钥只适合本机开发，`prod` profile 会拒绝该默认值。

```java
String key = AesUtil.generateKey();
String cipher = AesUtil.encrypt("sensitive", key);
String plain = AesUtil.decrypt(cipher, key);
```
