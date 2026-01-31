package com.rag.knowledgebase.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 错误处理配置
 * 
 * 配置错误处理相关的参数，如重试次数、超时时间等。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "rag.error-handling")
public class ErrorHandlingConfiguration {
    
    /**
     * 是否在错误响应中包含详细的堆栈信息（仅开发环境）
     */
    private boolean includeStackTrace = false;
    
    /**
     * 是否在错误响应中包含异常类名
     */
    private boolean includeExceptionClass = false;
    
    /**
     * 默认重试次数
     */
    private int defaultRetryCount = 3;
    
    /**
     * 重试间隔（毫秒）
     */
    private long retryIntervalMs = 1000;
    
    /**
     * 请求超时时间（毫秒）
     */
    private long requestTimeoutMs = 30000;
    
    /**
     * 文件处理超时时间（毫秒）
     */
    private long fileProcessingTimeoutMs = 300000; // 5分钟
    
    /**
     * 是否启用错误监控和统计
     */
    private boolean enableErrorMetrics = true;
    
    /**
     * 错误日志级别
     */
    private String errorLogLevel = "ERROR";
    
    /**
     * 是否向用户显示技术错误详情
     */
    private boolean showTechnicalDetails = false;
    
    /**
     * 错误消息的最大长度
     */
    private int maxErrorMessageLength = 500;
}