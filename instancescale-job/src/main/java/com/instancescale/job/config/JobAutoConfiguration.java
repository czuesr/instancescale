package com.instancescale.job.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * XXL-JOB 执行器：{@code instancescale.job.mode=xxl} 且 classpath 有 XXL。
 */
@AutoConfiguration
@ConditionalOnClass(XxlJobSpringExecutor.class)
@ConditionalOnExpression("'${instancescale.job.enabled:true}'.equalsIgnoreCase('true') && '${instancescale.job.mode:local}'.equalsIgnoreCase('xxl')")
@EnableConfigurationProperties(JobProperties.class)
public class JobAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public XxlJobSpringExecutor xxlJobExecutor(JobProperties properties) {
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(properties.getAdminAddresses());
        executor.setAccessToken(properties.getAccessToken());
        executor.setAppname(properties.getAppname());
        executor.setPort(Integer.parseInt(properties.getPort()));
        executor.setLogPath(properties.getLogPath());
        executor.setLogRetentionDays(Integer.parseInt(properties.getLogRetentionDays()));
        return executor;
    }
}
