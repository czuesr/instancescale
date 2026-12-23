//package com.instancescale.rocketmq.template.localmessage.annotation;
//
//import com.instancescale.rocketmq.template.localmessage.config.LocalMessageAutoConfiguration;
//import org.springframework.context.annotation.Import;
//
//import java.lang.annotation.*;
//
///**
// * 启用本地消息表功能
// *
// * <p>使用方式：
// * <pre>
// * &#64;SpringBootApplication
// * &#64;EnableLocalMessage
// * public class Application {
// *     public static void main(String[] args) {
// *         SpringApplication.run(Application.class, args);
// *     }
// * }
// * </pre>
// *
// * <p>启用后需要实现 {@link com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository} 接口
// *
// * @author instancescale
// * @since 1.0.0
// */
//@Target(ElementType.TYPE)
//@Retention(RetentionPolicy.RUNTIME)
//@Documented
//@Import(LocalMessageAutoConfiguration.class)
//public @interface EnableLocalMessage {
//}