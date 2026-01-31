package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 向量记录模型
 * 
 * 表示存储在向量数据库中的向量记录，包含向量数据和关联的文档片段信息。
 * 用于向量相似度搜索和检索。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VectorRecord {
    
    /**
     * 向量记录唯一标识符
     */
    private String id;
    
    /**
     * 关联的文档片段ID
     */
    private String chunkId;
    
    /**
     * 向量数据（嵌入向量）
     */
    private List<Float> vector;
    
    /**
     * 原始文本内容
     */
    private String content;
    
    /**
     * 向量元数据
     */
    private Map<String, String> metadata;
    
    /**
     * 相似度评分（检索时使用）
     */
    private float score;
    
    /**
     * 向量维度
     */
    private int dimension;
    
    /**
     * 创建时间戳
     */
    @Builder.Default
    private long timestamp = System.currentTimeMillis();
}