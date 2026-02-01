package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 错误响应模型
 * 
 * 统一的错误响应格式，用于向客户端返回错误信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {
    
    /**
     * 错误代码
     */
    private String errorCode;
    
    /**
     * 错误消息
     */
    private String message;
    
    /**
     * 错误详情
     */
    private String details;
    
    /**
     * 时间戳
     */
    private Long timestamp;
    
    /**
     * 请求路径
     */
    private String path;
    
    /**
     * 请求方法
     */
    private String method;
    
    /**
     * 设置错误详情
     */
    public void setDetails(String details) {
        this.details = details;
    }
}