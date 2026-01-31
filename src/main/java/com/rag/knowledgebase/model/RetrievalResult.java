package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 检索结果模型
 * 
 * 表示向量检索操作的结果，包含匹配的文档片段和相似度评分。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetrievalResult {
    
    /**
     * 文档片段
     */
    private DocumentChunk chunk;
    
    /**
     * 相似度评分
     */
    private float score;
    
    /**
     * 文档元数据
     */
    private DocumentMetadata documentMetadata;
    
    /**
     * 匹配的关键词（如果有）
     */
    private java.util.List<String> matchedKeywords;
    
    /**
     * 检索时的额外元数据
     */
    private Map<String, Object> retrievalMetadata;
    
    /**
     * 排名位置
     */
    private int rank;
    
    /**
     * 是否超过相似度阈值
     */
    private boolean aboveThreshold;
}