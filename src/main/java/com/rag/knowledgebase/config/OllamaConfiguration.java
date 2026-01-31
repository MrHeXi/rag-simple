package com.rag.knowledgebase.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Ollama服务配置类
 * 
 * 配置与本地Ollama API服务的连接参数，包括基础URL、超时设置等。
 * 支持通过配置文件动态调整连接参数。
 */
@Data
@Component
@ConfigurationProperties(prefix = "ollama")
public class OllamaConfiguration {
    
    /**
     * Ollama API服务的基础URL
     * 默认为本地部署的标准端口
     */
    private String baseUrl = "http://localhost:11434";
    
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
     * 用于控制读取响应数据的最大等待时间
     */
    private Duration readTimeout = Duration.ofSeconds(60);
    
    /**
     * 最大重试次数
     * 当请求失败时的重试次数
     */
    private int maxRetries = 3;
    
    /**
     * 重试间隔时间
     * 重试之间的等待时间
     */
    private Duration retryInterval = Duration.ofSeconds(1);
}