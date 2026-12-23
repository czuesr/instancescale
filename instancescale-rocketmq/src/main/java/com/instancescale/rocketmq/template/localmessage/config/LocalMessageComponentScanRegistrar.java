//package com.instancescale.rocketmq.template.localmessage.config;
//
//import com.instancescale.rocketmq.template.localmessage.annotation.EnableLocalMessageScan;
//import org.springframework.beans.factory.support.BeanDefinitionRegistry;
//import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
//import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
//import org.springframework.core.type.AnnotationMetadata;
//import org.springframework.core.type.filter.AnnotationTypeFilter;
//import org.springframework.stereotype.Component;
//
//import java.util.Arrays;
//import java.util.HashSet;
//import java.util.Map;
//import java.util.Set;
//import java.util.stream.Collectors;
//
///**
// * 本地消息组件扫描注册器
// */
//public class LocalMessageComponentScanRegistrar implements ImportBeanDefinitionRegistrar {
//
//    @Override
//    public void registerBeanDefinitions(AnnotationMetadata importingClassMetadata, BeanDefinitionRegistry registry) {
//        // 获取 @EnableLocalMessageScan 注解的属性
//        Map<String, Object> attributes = importingClassMetadata.getAnnotationAttributes(EnableLocalMessageScan.class.getName());
//        if (attributes == null) {
//            return;
//        }
//
//        // 获取要扫描的包路径
//        Set<String> basePackages = getBasePackages(attributes);
//        if (basePackages.isEmpty()) {
//            return;
//        }
//
//        // 创建扫描器并扫描组件
//        ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner(registry, false);
//        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
//
//        for (String basePackage : basePackages) {
//            scanner.scan(basePackage);
//        }
//    }
//
//    private Set<String> getBasePackages(Map<String, Object> attributes) {
//        Set<String> packages = new HashSet<>();
//
//        // 获取 basePackages 数组
//        String[] basePackages = (String[]) attributes.get("basePackages");
//        if (basePackages != null && basePackages.length > 0) {
//            packages.addAll(Arrays.asList(basePackages));
//        }
//
//        // 获取 value 数组（互为别名）
//        String[] value = (String[]) attributes.get("value");
//        if (value != null && value.length > 0) {
//            packages.addAll(Arrays.asList(value));
//        }
//
//        // 过滤掉空字符串
//        packages = packages.stream()
//                .filter(pkg -> pkg != null && !pkg.isEmpty())
//                .collect(Collectors.toSet());
//
//        return packages;
//    }
//}