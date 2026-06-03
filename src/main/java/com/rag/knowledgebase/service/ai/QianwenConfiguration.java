package com.rag.knowledgebase.service.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 通义千问服务配置类
 * 
 * 配置与阿里云通义千问API服务的连接参数，包括API密钥、基础URL、超时设置等。
 * 支持通过配置文件动态调整连接参数。
 */
@Data
@Component
@ConfigurationProperties(prefix = "qianwen")
public class QianwenConfiguration {
    
    /**
     * 通义千问API的基础URL
     * 默认为阿里云官方API地址
     */
    private String baseUrl = "https://dashscope.aliyuncs.com";
    
    /**
     * 通义千问API密钥
     * 必须配置有效的API密钥才能使用通义千问服务
     */
    private String apiKey;
    
    /**
     * 默认的嵌入模型
     */
    private String defaultEmbeddingModel = "text-embedding-v1";
    
    /**
     * 默认的LLM模型
     */
    private String defaultLlmModel = "qwen-turbo";
    
    /**
     * 请求超时时间
     * 用于控制单个API请求的最大等待时间
     */
    private Duration timeout = Duration.ofSeconds(30);
    
    /**
     * 连接超时时间
     * 用于控制建立连接的最大等待时间
     */
    private Duration connectTimeout = Duration.ofSeconds(10);
    
    /**
     * 读取超时时间
     * 用于控制流式响应的读取超时
     */
    private Duration readTimeout = Duration.ofMinutes(5);
    
    /**
     * 最大重试次数
     */
    private int maxRetries = 3;
    
    /**
     * 重试间隔时间
     */
    private Duration retryInterval = Duration.ofSeconds(1);
    
    /**
     * 工作空间ID（可选）
     * 用于企业版账户
     */
    private String workspaceId;
    
    /**
     * 是否启用调试日志
     */
    private boolean debugEnabled = false;
    
    /**
     * API版本
     */
    private String apiVersion = "v1";
}