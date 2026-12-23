package com.instancescale.excel.listener;

import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.read.listener.ReadListener;
import com.instancescale.common.utils.AssertUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Excel 导入数据读取监听器。
 * <p>
 * 实现 EasyExcel 的 {@link ReadListener} 接口，
 * 用于逐行读取 Excel 数据并在内存中累积存储。
 * 支持通过 {@link Consumer} 回调对每行数据进行自定义校验。
 * </p>
 *
 * <p>使用示例:</p>
 * <pre>
 * ExcelImportListener&lt;UserDTO&gt; listener = new ExcelImportListener&lt;&gt;(user -&gt; {
 *     AssertUtil.notBlank(user.getName(), "姓名不能为空");
 *     AssertUtil.notNull(user.getAge(), "年龄不能为空");
 * });
 * List&lt;UserDTO&gt; dataList = ExcelUtil.importData(filePath, UserDTO.class, listener);
 * </pre>
 *
 * @param <T> 数据行对应的实体类型
 * @author InstanceScale
 */
public class ExcelImportListener<T> implements ReadListener<T> {

    /** 已读取的数据列表 */
    private final List<T> dataList = new ArrayList<>();

    /** 数据校验回调（可为 null） */
    private final Consumer<T> validator;

    /**
     * 构造方法。
     *
     * @param validator 数据校验回调，对每行数据执行校验逻辑；传入 null 则跳过校验
     */
    public ExcelImportListener(Consumer<T> validator) {
        this.validator = validator;
    }

    /**
     * 逐行回调处理方法。
     * <p>
     * 每解析出一行数据时调用此方法。
     * 若配置了校验回调，先执行校验逻辑，校验通过后将数据添加到列表中。
     * </p>
     *
     * @param data    当前行解析出的数据对象
     * @param context 分析上下文（包含当前行号、Sheet 信息等）
     */
    @Override
    public void invoke(T data, AnalysisContext context) {
        // 执行数据校验回调（如果配置了校验器）
        if (validator != null) {
            validator.accept(data);
        }
        // 将校验通过的数据添加到累积列表中
        dataList.add(data);
    }

    /**
     * 所有数据读取完成后的回调。
     * <p>本实现中无需额外处理，留空。</p>
     *
     * @param context 分析上下文
     */
    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
    }

    /**
     * 获取所有已读取的数据列表。
     *
     * @return 数据列表
     */
    public List<T> getDataList() {
        return dataList;
    }
}
