package com.instancescale.aiskill.annotation;
import com.instancescale.aiskill.core.SkillSource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 ToolCallbackProvider 对应的 Tools 元数据。
 *
 * <p>两阶段 Agent 执行模式中的元信息注解：标注在 ToolCallbackProvider 实现类上，
 * 提供 Skill 的 id、name、description、source 等元信息。</p>
 *
 * <p>使用示例：</p>
 * <pre>
 * &#64;ToolDefinition(id = "weather", name = "天气查询", description = "查询指定城市的天气信息")
 * public class WeatherToolProvider implements ToolCallbackProvider { ... }
 * </pre>
 *
 * <p>SkillIdResolver 会在注册阶段解析此注解，构建 SkillCatalog 中的 Skill 元数据。</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ToolDefinition {

    String id() default "";

    String name() default "";

    String description() default "";

    SkillSource source() default SkillSource.LOCAL;
}