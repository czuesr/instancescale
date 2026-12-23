package com.instancescale.excel.handler;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.read.listener.ReadListener;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Excel 工具类。
 * <p>
 * 基于 Alibaba EasyExcel 封装的 Excel 读写工具类，
 * 提供便捷的 Excel 导出（下载）和导入（读取）功能。
 * </p>
 *
 * <p>所有方法均为静态方法，工具类不可实例化。</p>
 *
 * @author InstanceScale
 */
public final class ExcelUtil {

    /** 私有构造方法，防止工具类被实例化 */
    private ExcelUtil() {
    }

    /**
     * 导出数据到 Excel 文件并写入 HTTP 响应流。
     * <p>
     * 将数据列表写入指定 sheet 名称的 Excel 文件，
     * 并通过 HTTP 响应头设置附件下载。
     * </p>
     *
     * @param <T>        数据行对应的实体类型
     * @param response   HTTP 响应对象
     * @param sheetName  Sheet 名称（同时用作下载文件名）
     * @param data       要导出的数据列表
     * @param clazz      数据行实体的 Class 对象
     * @throws IOException 写入响应流时可能抛出的 IO 异常
     */
    public static <T> void export(HttpServletResponse response, String sheetName, List<T> data, Class<T> clazz) throws IOException {
        // 1. 设置响应内容类型为 Excel 文件 MIME 类型
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        // 2. 设置响应字符编码为 UTF-8
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 3. 对文件名进行 URL 编码，处理中文和空格
        String fileName = URLEncoder.encode(sheetName, StandardCharsets.UTF_8.name()).replace("\\+", "%20");
        // 4. 设置 Content-Disposition 响应头，触发浏览器下载
        response.setHeader("Content-Disposition", "attachment;filename=" + fileName + ".xlsx");

        // 5. 使用 EasyExcel 写入数据到响应输出流
        EasyExcel.write(response.getOutputStream(), clazz).sheet(sheetName).doWrite(data);
    }

    /**
     * 从指定文件路径导入 Excel 数据。
     * <p>
     * 读取 Excel 文件的第一个 Sheet，并将数据行转换为指定的实体类型列表。
     * 支持通过 {@link ReadListener} 对每行数据进行校验或预处理。
     * </p>
     *
     * @param <T>      数据行对应的实体类型
     * @param filePath Excel 文件路径
     * @param clazz    数据行实体的 Class 对象
     * @param listener 读取监听器（可用于数据校验、预处理等）
     * @return 解析后的数据列表
     */
    public static <T> List<T> importData(String filePath, Class<T> clazz, ReadListener<T> listener) {
        // 使用 EasyExcel 读取 Excel 文件
        // 1. filePath - Excel 文件路径
        // 2. clazz - 数据行映射的目标实体类型
        // 3. listener - 读取监听器，用于数据校验和预处理
        // sheet() - 读取第一个 Sheet
        // doReadSync() - 同步读取所有数据并返回列表
        return EasyExcel.read(filePath, clazz, listener).sheet().doReadSync();
    }
}
