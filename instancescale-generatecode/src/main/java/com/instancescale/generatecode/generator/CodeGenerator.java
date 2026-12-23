package com.instancescale.generatecode.generator;

import com.instancescale.generatecode.model.GeneratorConfigModel;

/**
 * 代码生成器接口。
 * <p>
 * 定义代码生成的核心能力，支持两种生成模式：
 * <ul>
 *   <li>{@link #generate(GeneratorConfigModel)} — 根据指定配置生成代码</li>
 *   <li>{@link #generateAll()} — 根据全局配置（application.yml）生成代码</li>
 * </ul>
 * </p>
 *
 * @author InstanceScale
 */
public interface CodeGenerator {

    /**
     * 根据指定的配置模型生成代码。
     *
     * @param config 代码生成配置，包含表名、包名、输出目录等信息
     */
    void generate(GeneratorConfigModel config);

    /**
     * 根据全局配置（来自 {@link com.instancescale.generatecode.config.GeneratorProperties}）生成所有代码。
     * <p>
     * 通常在应用启动时或通过配置触发调用。
     * </p>
     */
    void generateAll();
}
