package com.rag.knowledgebase.service.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * OpenAI服务配置类
 * 
 * 配置与OpenAI API服务的连接参数，包括API密钥、基础URL、超时设置等。
 * 支持通过配置文件动态调整连接参数。
 */
@Data
@Component
@ConfigurationProperties(prefix = "openai")
public class OpenAIConfiguration {
    
    /**
     * OpenAI API的基础URL
     * 默认为官方API地址，也可以配置为代理地址
     */
    private String baseUrl = "https://api.openai.com";
    
    /**
     * OpenAI API密钥
     * 必须配置有效的API密钥才能使用OpenAI服务
     */
    private String apiKey;
    
    /**
     * 默认的嵌入模型
     */
    private String defaultEmbeddingModel = "text-embedding-ada-002";
    
    /**
     * 默认的LLM模型
     */
    private String defaultLlmModel = "gpt-3.5-turbo";
    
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
     * 组织ID（可选）
     * 用于OpenAI企业账户
     */
    private String organizationId;
    
    /**
     * 是否启用调试日志
     */
    private boolean debugEnabled = false;
}