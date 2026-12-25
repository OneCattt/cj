package com.cj.cms.dto;

import java.util.List;

/**
 * 产品 Excel 导入执行结果（Issue #15 · Q60）。
 * 逐行判定成功与失败，错误行精确返回行号与原因，失败项绝不计为成功。
 */
public class ProductExcelImportResponse {

    /** Excel 中读取的数据总行数（不含表头与全空行） */
    private int totalRows;

    /** 成功写入（新建 + 更新）的产品行数 */
    private int successCount;

    /** 其中新创建的产品行数 */
    private int createdCount;

    /** 其中更新已有产品的行数 */
    private int updatedCount;

    /** 校验或写入失败的行数 */
    private int failedCount;

    /** 识别到的表头列名列表（用于确认旧模板缺列是否跳过覆盖） */
    private List<String> detectedColumns;

    /** 行级错误详情列表 */
    private List<RowError> errors;

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(int successCount) {
        this.successCount = successCount;
    }

    public int getCreatedCount() {
        return createdCount;
    }

    public void setCreatedCount(int createdCount) {
        this.createdCount = createdCount;
    }

    public int getUpdatedCount() {
        return updatedCount;
    }

    public void setUpdatedCount(int updatedCount) {
        this.updatedCount = updatedCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public void setFailedCount(int failedCount) {
        this.failedCount = failedCount;
    }

    public List<String> getDetectedColumns() {
        return detectedColumns;
    }

    public void setDetectedColumns(List<String> detectedColumns) {
        this.detectedColumns = detectedColumns;
    }

    public List<RowError> getErrors() {
        return errors;
    }

    public void setErrors(List<RowError> errors) {
        this.errors = errors;
    }

    /**
     * Excel 导入单行错误定位明细。
     */
    public static class RowError {

        /** 1-based Excel 行号（第 1 行为表头，数据行从 2 开始） */
        private int rowNumber;

        /** 出错行的标识信息（产品名/型号/slug） */
        private String identifier;

        /** 错误原因说明 */
        private String message;

        public RowError() {
        }

        public RowError(int rowNumber, String identifier, String message) {
            this.rowNumber = rowNumber;
            this.identifier = identifier;
            this.message = message;
        }

        public int getRowNumber() {
            return rowNumber;
        }

        public void setRowNumber(int rowNumber) {
            this.rowNumber = rowNumber;
        }

        public String getIdentifier() {
            return identifier;
        }

        public void setIdentifier(String identifier) {
            this.identifier = identifier;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }
    }
}
