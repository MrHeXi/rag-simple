package com.rag.knowledgebase.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG系统核心配置类
 * 
 * 支持通过配置文件动态切换不同的模型和数据库组件，实现模块化架构。
 * 配置包括嵌入模型、LLM模型、文档处理参数和向量数据库类型等。
 */
@Data
@Component
@ConfigurationProperties(prefix = "rag")
public class RAGConfiguration {
    
    /**
     * 嵌入模型名称，用于文档和问题的向量化
     * 默认使用nomic-embed-text模型
     */
    private String embeddingModel = "nomic-embed-text";
    
    /**
     * 大语言模型名称，用于生成回答
     * 默认使用DeepSeek R1 1.5B模型
     */
    private String llmModel = "deepseek-r1:1.5b";
    
    /**
     * 文档切片大小（字符数）
     * 控制每个文档片段的最大长度
     */
    private int chunkSize = 1000;
    
    /**
     * 文档切片重叠大小（字符数）
     * 确保相邻片段之间有重叠，避免信息丢失
     */
    private int chunkOverlap = 200;
    
    /**
     * 检索时返回的最大相关文档片段数量
     */
    private int maxRetrievalResults = 5;
    
    /**
     * 向量数据库类型
     * 支持 "redis" (Redis Search) 或 "h2-lucene" (H2+Lucene)
     */
    private String vectorDatabase = "redis";
    
    /**
     * 相似度搜索的最小阈值
     * 低于此阈值的结果将被过滤
     */
    private double similarityThreshold = 0.7;
    
    /**
     * LLM生成回答时的最大token数量
     */
    private int maxTokens = 2000;
    
    /**
     * LLM生成的温度参数，控制回答的随机性
     * 0.0表示完全确定性，1.0表示最大随机性
     */
    private double temperature = 0.1;
}