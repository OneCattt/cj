package com.cj.cms.dto;

import jakarta.validation.constraints.Min;

/**
 * 媒体图片裁剪请求参数（Issue #20）。
 * 裁剪从保留的原图重新生成派生压缩图，绝不覆盖原图也不额外计入存储额度。
 */
public class CropMediaRequest {

    /** 裁剪起始 X 坐标（像素，>= 0） */
    @Min(value = 0, message = "裁剪 X 坐标不能为负数")
    private int x;

    /** 裁剪起始 Y 坐标（像素，>= 0） */
    @Min(value = 0, message = "裁剪 Y 坐标不能为负数")
    private int y;

    /** 裁剪宽度（像素，>= 1） */
    @Min(value = 1, message = "裁剪宽度至少为 1 像素")
    private int width;

    /** 裁剪高度（像素，>= 1） */
    @Min(value = 1, message = "裁剪高度至少为 1 像素")
    private int height;

    public int getX() {
        return x;
    }

    public void setX(int x) {
        this.x = x;
    }

    public int getY() {
        return y;
    }

    public void setY(int y) {
        this.y = y;
    }

    public int getWidth() {
        return width;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }
}
