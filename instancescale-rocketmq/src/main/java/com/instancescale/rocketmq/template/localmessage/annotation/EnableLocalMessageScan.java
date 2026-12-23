//package com.instancescale.rocketmq.template.localmessage.annotation;
//
//import com.instancescale.rocketmq.template.localmessage.config.LocalMessageComponentScanRegistrar;
//import org.springframework.context.annotation.Import;
//
//import java.lang.annotation.*;
//
///**
// * 扫描本地消息相关组件
// *
// * <p>用于指定 {@link com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository} 的实现类所在包
// *
// * <p>使用示例：
// * <pre>
// * &#64;SpringBootApplication
// * &#64;EnableLocalMessage
// * &#64;EnableLocalMessageScan(basePackages = "com.example.repository")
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
//@Import(LocalMessageComponentScanRegistrar.class)
//public @interface EnableLocalMessageScan {
//
//    /**
//     * 要扫描的包路径
//     */
//    String[] basePackages() default {};
//
//    /**
//     * 要扫描的包路径（与 basePackages 互为别名）
//     */
//    String[] value() default {};
//}