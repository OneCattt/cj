package com.cj.cms.dto;

import java.util.List;

/**
 * 批量上传图片逐项结果视图对象（Issue #20）。
 * 单张上传失败绝不影响同批次其他有效文件。
 */
public class BatchMediaUploadResponse {

    /** 批次文件总数 */
    private int total;

    /** 成功数量 */
    private int successCount;

    /** 失败数量 */
    private int failedCount;

    /** 逐文件上传结果列表 */
    private List<ItemResult> items;

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(int successCount) {
        this.successCount = successCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public void setFailedCount(int failedCount) {
        this.failedCount = failedCount;
    }

    public List<ItemResult> getItems() {
        return items;
    }

    public void setItems(List<ItemResult> items) {
        this.items = items;
    }

    /**
     * 批量上传单文件结果。
     */
    public static class ItemResult {

        /** 批次内顺序号（0-based） */
        private int index;

        /** 原始文件名 */
        private String originalName;

        /** 是否上传成功 */
        private boolean success;

        /** 成功后的素材视图对象，失败时为空 */
        private MediaAssetResponse asset;

        /** 失败原因，成功时为空 */
        private String errorMessage;

        public int getIndex() {
            return index;
        }

        public void setIndex(int index) {
            this.index = index;
        }

        public String getOriginalName() {
            return originalName;
        }

        public void setOriginalName(String originalName) {
            this.originalName = originalName;
        }

        public boolean isSuccess() {
            return success;
        }

        public void setSuccess(boolean success) {
            this.success = success;
        }

        public MediaAssetResponse getAsset() {
            return asset;
        }

        public void setAsset(MediaAssetResponse asset) {
            this.asset = asset;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }
    }
}
