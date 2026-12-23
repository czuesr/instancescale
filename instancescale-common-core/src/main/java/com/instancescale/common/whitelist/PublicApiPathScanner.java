package com.instancescale.common.whitelist;

import com.instancescale.common.annotation.PublicAllApi;
import com.instancescale.common.annotation.PublicApi;
import com.instancescale.common.annotation.PublicIdmApi;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.condition.PathPatternsRequestCondition;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 从 Spring MVC 映射里收集带公开注解的接口，供网关白名单使用。
 * <p>{@code PublicApi} 写入用户端，{@code PublicIdmApi} 写入管理端，{@code PublicAllApi} 两边都写。
 * 未标注的映射忽略。条目为「方法 + 空格 + 路径」，方法未限定时记为 {@code *}。</p>
 */
@Slf4j
@RequiredArgsConstructor
public class PublicApiPathScanner {

    private final RequestMappingHandlerMapping handlerMapping;

    /**
     * 一次扫描得到的用户端与管理端白名单条目。
     */
    @Getter
    @RequiredArgsConstructor
    public static class ScanResult {
        private final Set<String> userPaths;
        private final Set<String> adminPaths;
    }

    public ScanResult scan() {
        Set<String> userPaths = new LinkedHashSet<>();
        Set<String> adminPaths = new LinkedHashSet<>();

        Map<RequestMappingInfo, HandlerMethod> handlerMethods = handlerMapping.getHandlerMethods();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            HandlerMethod handlerMethod = entry.getValue();
            RequestMappingInfo info = entry.getKey();

            Set<String> patterns = resolvePatterns(info);
            Set<String> methods = resolveMethods(info);

            Domain domain = detectDomain(handlerMethod);
            for (String pattern : patterns) {
                for (String method : methods) {
                    String pathEntry = method + " " + pattern;
                    switch (domain) {
                        case USER:
                            userPaths.add(pathEntry);
                            break;
                        case ADMIN:
                            adminPaths.add(pathEntry);
                            break;
                        case ALL:
                            userPaths.add(pathEntry);
                            adminPaths.add(pathEntry);
                            break;
                    }
                }
            }
        }

        log.info("Whitelist scanned: {} user paths, {} admin paths", userPaths.size(), adminPaths.size());
        return new ScanResult(userPaths, adminPaths);
    }

    private Set<String> resolveMethods(RequestMappingInfo info) {
        Set<String> methods = new LinkedHashSet<>();
        Set<RequestMethod> methodConditions = info.getMethodsCondition().getMethods();
        if (methodConditions != null && !methodConditions.isEmpty()) {
            for (RequestMethod m : methodConditions) {
                methods.add(m.name());
            }
        } else {
            methods.add("*");
        }
        return methods;
    }

    private Set<String> resolvePatterns(RequestMappingInfo info) {
        Set<String> patterns = new LinkedHashSet<>();
        PathPatternsRequestCondition pathCondition = info.getPathPatternsCondition();
        if (pathCondition != null) {
            patterns.addAll(pathCondition.getPatternValues());
        } else if (info.getPatternsCondition() != null) {
            patterns.addAll(info.getPatternsCondition().getPatterns());
        }
        return patterns;
    }

    private Domain detectDomain(HandlerMethod handlerMethod) {
        if (handlerMethod.hasMethodAnnotation(PublicAllApi.class)
                || handlerMethod.getBeanType().isAnnotationPresent(PublicAllApi.class)) {
            return Domain.ALL;
        }
        if (handlerMethod.hasMethodAnnotation(PublicApi.class)
                || handlerMethod.getBeanType().isAnnotationPresent(PublicApi.class)) {
            return Domain.USER;
        }
        if (handlerMethod.hasMethodAnnotation(PublicIdmApi.class)
                || handlerMethod.getBeanType().isAnnotationPresent(PublicIdmApi.class)) {
            return Domain.ADMIN;
        }
        return Domain.NONE;
    }

    private enum Domain {
        USER, ADMIN, ALL, NONE
    }
}
