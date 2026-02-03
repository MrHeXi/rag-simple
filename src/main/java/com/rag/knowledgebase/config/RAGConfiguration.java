package com.rag.knowledgebase.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Objects;

/**
 * RAG系统核心配置类
 * 
 * 支持通过配置文件动态切换不同的模型和数据库组件，实现模块化架构。
 * 配置包括嵌入模型、LLM模型、文档处理参数和向量数据库类型等。
 * 
 * 支持运行时动态配置更新，当配置发生变化时会发布配置变更事件。
 */
@Data
@Slf4j
@Component
@ConfigurationProperties(prefix = "rag")
public class RAGConfiguration {
    
    private final ApplicationEventPublisher eventPublisher;
    
    public RAGConfiguration(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }
    
    /**
     * 嵌入模型名称，用于文档和问题的向量化
     * 默认使用nomic-embed-text模型
     */
    @NotBlank(message = "嵌入模型名称不能为空")
    private String embeddingModel = "nomic-embed-text";
    
    /**
     * 大语言模型名称，用于生成回答
     * 默认使用DeepSeek R1 1.5B模型
     */
    @NotBlank(message = "LLM模型名称不能为空")
    private String llmModel = "deepseek-r1:1.5b";
    
    /**
     * 文档切片大小（字符数）
     * 控制每个文档片段的最大长度
     */
    @Min(value = 100, message = "文档切片大小不能小于100字符")
    @Max(value = 10000, message = "文档切片大小不能超过10000字符")
    private int chunkSize = 1000;
    
    /**
     * 文档切片重叠大小（字符数）
     * 确保相邻片段之间有重叠，避免信息丢失
     */
    @Min(value = 0, message = "文档切片重叠不能为负数")
    @Max(value = 1000, message = "文档切片重叠不能超过1000字符")
    private int chunkOverlap = 200;
    
    /**
     * 检索时返回的最大相关文档片段数量
     */
    @Min(value = 1, message = "检索结果数量不能小于1")
    @Max(value = 20, message = "检索结果数量不能超过20")
    private int maxRetrievalResults = 5;
    
    /**
     * 向量数据库类型
     * 支持 "redis" (Redis Search) 或 "h2-lucene" (H2+Lucene)
     */
    @Pattern(regexp = "^(redis|h2-lucene)$", message = "向量数据库类型必须是 redis 或 h2-lucene")
    private String vectorDatabase = "redis";
    
    /**
     * AI服务提供商类型
     * 支持 "ollama" (本地Ollama), "openai" (OpenAI API), "claude" (Anthropic Claude)等
     */
    @Pattern(regexp = "^(ollama|openai|claude|qianwen|wenxin)$", 
             message = "AI服务提供商必须是 ollama, openai, claude, qianwen 或 wenxin")
    private String aiProvider = "ollama";
    
    /**
     * 相似度搜索的最小阈值
     * 低于此阈值的结果将被过滤
     */
    @DecimalMin(value = "0.0", message = "相似度阈值不能小于0.0")
    @DecimalMax(value = "1.0", message = "相似度阈值不能大于1.0")
    private double similarityThreshold = 0.7;
    
    /**
     * LLM生成回答时的最大token数量
     */
    @Min(value = 100, message = "最大token数量不能小于100")
    @Max(value = 8000, message = "最大token数量不能超过8000")
    private int maxTokens = 2000;
    
    /**
     * LLM生成的温度参数，控制回答的随机性
     * 0.0表示完全确定性，1.0表示最大随机性
     */
    @DecimalMin(value = "0.0", message = "温度参数不能小于0.0")
    @DecimalMax(value = "2.0", message = "温度参数不能大于2.0")
    private double temperature = 0.1;
    
    /**
     * 支持的嵌入模型列表
     */
    private List<String> supportedEmbeddingModels = List.of(
        "nomic-embed-text",
        "mxbai-embed-large",
        "all-minilm",
        "bge-large"
    );
    
    /**
     * 支持的LLM模型列表
     */
    private List<String> supportedLlmModels = List.of(
        "deepseek-r1:1.5b",
        "deepseek-r1:7b",
        "llama3.2:3b",
        "llama3.2:1b",
        "qwen2.5:7b",
        "qwen2.5:3b"
    );
    
    /**
     * 是否启用配置热更新
     */
    private boolean enableHotReload = true;
    
    /**
     * 配置验证模式：strict（严格）或 lenient（宽松）
     */
    @Pattern(regexp = "^(strict|lenient)$", message = "验证模式必须是 strict 或 lenient")
    private String validationMode = "strict";
    
    // 用于检测配置变更的私有字段
    private transient String previousEmbeddingModel;
    private transient String previousLlmModel;
    private transient String previousVectorDatabase;
    
    @PostConstruct
    public void init() {
        log.info("RAG配置初始化完成: embeddingModel={}, llmModel={}, vectorDatabase={}", 
                embeddingModel, llmModel, vectorDatabase);
        
        // 保存初始配置状态
        this.previousEmbeddingModel = this.embeddingModel;
        this.previousLlmModel = this.llmModel;
        this.previousVectorDatabase = this.vectorDatabase;
    }
    
    /**
     * 更新嵌入模型配置
     */
    public void updateEmbeddingModel(String newModel) {
        if (!Objects.equals(this.embeddingModel, newModel)) {
            String oldModel = this.embeddingModel;
            this.embeddingModel = newModel;
            
            log.info("嵌入模型配置已更新: {} -> {}", oldModel, newModel);
            
            if (enableHotReload) {
                publishConfigurationChangeEvent("embeddingModel", oldModel, newModel);
            }
        }
    }
    
    /**
     * 更新LLM模型配置
     */
    public void updateLlmModel(String newModel) {
        if (!Objects.equals(this.llmModel, newModel)) {
            String oldModel = this.llmModel;
            this.llmModel = newModel;
            
            log.info("LLM模型配置已更新: {} -> {}", oldModel, newModel);
            
            if (enableHotReload) {
                publishConfigurationChangeEvent("llmModel", oldModel, newModel);
            }
        }
    }
    
    /**
     * 更新向量数据库配置
     */
    public void updateVectorDatabase(String newDatabase) {
        if (!Objects.equals(this.vectorDatabase, newDatabase)) {
            String oldDatabase = this.vectorDatabase;
            this.vectorDatabase = newDatabase;
            
            log.info("向量数据库配置已更新: {} -> {}", oldDatabase, newDatabase);
            
            if (enableHotReload) {
                publishConfigurationChangeEvent("vectorDatabase", oldDatabase, newDatabase);
            }
        }
    }
    
    /**
     * 更新AI服务提供商配置
     */
    public void updateAiProvider(String newProvider) {
        if (!Objects.equals(this.aiProvider, newProvider)) {
            String oldProvider = this.aiProvider;
            this.aiProvider = newProvider;
            
            log.info("AI服务提供商配置已更新: {} -> {}", oldProvider, newProvider);
            
            if (enableHotReload) {
                publishConfigurationChangeEvent("aiProvider", oldProvider, newProvider);
            }
        }
    }
    
    /**
     * 检查嵌入模型是否受支持
     */
    public boolean isEmbeddingModelSupported(String model) {
        return supportedEmbeddingModels.contains(model);
    }
    
    /**
     * 检查LLM模型是否受支持
     */
    public boolean isLlmModelSupported(String model) {
        return supportedLlmModels.contains(model);
    }
    
    /**
     * 检查向量数据库类型是否受支持
     */
    public boolean isVectorDatabaseSupported(String database) {
        return "redis".equals(database) || "h2-lucene".equals(database);
    }
    
    /**
     * 检查AI服务提供商是否受支持
     */
    public boolean isAiProviderSupported(String provider) {
        return "ollama".equals(provider) || "openai".equals(provider) || 
               "claude".equals(provider) || "qianwen".equals(provider) || 
               "wenxin".equals(provider);
    }
    
    /**
     * 验证配置的有效性
     */
    public boolean isValid() {
        return isEmbeddingModelSupported(embeddingModel) &&
               isLlmModelSupported(llmModel) &&
               isVectorDatabaseSupported(vectorDatabase) &&
               isAiProviderSupported(aiProvider) &&
               chunkSize > chunkOverlap &&
               similarityThreshold >= 0.0 && similarityThreshold <= 1.0 &&
               temperature >= 0.0 && temperature <= 2.0;
    }
    
    /**
     * 获取配置摘要信息
     */
    public String getConfigurationSummary() {
        return String.format(
            "RAG配置 [AI提供商: %s, 嵌入模型: %s, LLM模型: %s, 向量数据库: %s, 切片大小: %d, 检索数量: %d]",
            aiProvider, embeddingModel, llmModel, vectorDatabase, chunkSize, maxRetrievalResults
        );
    }
    
    /**
     * 发布配置变更事件
     */
    private void publishConfigurationChangeEvent(String propertyName, Object oldValue, Object newValue) {
        ConfigurationChangeEvent event = new ConfigurationChangeEvent(this, propertyName, oldValue, newValue);
        eventPublisher.publishEvent(event);
        log.debug("已发布配置变更事件: {}", event);
    }
    
    /**
     * 配置变更事件类
     */
    public static class ConfigurationChangeEvent {
        private final Object source;
        private final String propertyName;
        private final Object oldValue;
        private final Object newValue;
        private final long timestamp;
        
        public ConfigurationChangeEvent(Object source, String propertyName, Object oldValue, Object newValue) {
            this.source = source;
            this.propertyName = propertyName;
            this.oldValue = oldValue;
            this.newValue = newValue;
            this.timestamp = System.currentTimeMillis();
        }
        
        // Getters
        public Object getSource() { return source; }
        public String getPropertyName() { return propertyName; }
        public Object getOldValue() { return oldValue; }
        public Object getNewValue() { return newValue; }
        public long getTimestamp() { return timestamp; }
        
        @Override
        public String toString() {
            return String.format("ConfigurationChangeEvent{property='%s', oldValue='%s', newValue='%s', timestamp=%d}",
                    propertyName, oldValue, newValue, timestamp);
        }
    }
}