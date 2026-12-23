//package com.instancescale.rocketmq.template.localmessage.annotation;
//
//import org.springframework.context.annotation.Import;
//import org.springframework.scheduling.annotation.EnableScheduling;
//
//import java.lang.annotation.*;
//
///**
// * 启用本地消息表功能（完整版，包含定时任务扫描）
// *
// * <p>等同于 &#64;EnableLocalMessage + &#64;EnableScheduling
// *
// * <p>使用示例：
// * <pre>
// * &#64;SpringBootApplication
// * &#64;EnableLocalMessageFull
// * public class Application {
// *     public static void main(String[] args) {
// *         SpringApplication.run(Application.class, args);
// *     }
// * }
// * </pre>
// *
// * @author instancescale
// * @since 1.0.0
// */
//@Target(ElementType.TYPE)
//@Retention(RetentionPolicy.RUNTIME)
//@Documented
//@EnableLocalMessage
//@EnableScheduling
//public @interface EnableLocalMessageFull {
//}