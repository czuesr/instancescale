package com.instancescale.trace;

import org.springframework.core.task.TaskDecorator;

import java.util.Map;

/**
 * MDC 链路上下文跨线程传递装饰器。
 * <p>
 * 实现 {@link TaskDecorator} 接口，用于线程池任务提交时：
 * <ol>
 *   <li>捕获提交线程的完整 MDC 上下文（含 traceId/spanId 及业务自定义键）</li>
 *   <li>在工作线程执行任务前恢复该上下文</li>
 *   <li>任务执行完毕后恢复工作线程原有的 MDC 上下文，防止线程复用导致链路串味</li>
 * </ol>
 * </p>
 * <p>
 * 使用示例：
 * <pre>
 * executor.setTaskDecorator(new MdcTraceTaskDecorator());
 * </pre>
 * </p>
 *
 * @author InstanceScale
 */
public class MdcTraceTaskDecorator implements TaskDecorator {

    /**
     * 装饰 Runnable，使其在执行时携带提交线程的 MDC 上下文。
     *
     * @param runnable 原始任务
     * @return 装饰后的任务，执行时会自动传递和恢复 MDC 上下文
     */
    @Override
    public Runnable decorate(Runnable runnable) {
        // 捕获提交线程（调用线程）的 MDC 上下文快照
        Map<String, String> contextMap = TraceContext.copyContextMap();
        return () -> {
            // 保存工作线程原有的 MDC 上下文
            Map<String, String> previous = TraceContext.copyContextMap();
            // 恢复提交线程的 MDC 上下文到工作线程
            TraceContext.restore(contextMap);
            try {
                // 执行实际任务
                runnable.run();
            } finally {
                // 任务执行完毕，恢复工作线程原有的 MDC 上下文
                TraceContext.restore(previous);
            }
        };
    }
}
