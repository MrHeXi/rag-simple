package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 聊天请求模型
 * 
 * 表示用户发送的问答请求，包含问题内容和相关参数。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {
    
    /**
     * 用户问题
     */
    private String question;
    
    /**
     * 会话ID（用于会话管理）
     */
    private String sessionId;
    
    /**
     * 请求参数（如温度、最大token数等）
     */
    private Map<String, Object> parameters;
    
    /**
     * 用户ID（如果有用户系统）
     */
    private String userId;
    
    /**
     * 指定搜索的文档ID列表（可选，为空则搜索所有文档）
     */
    private java.util.List<String> documentIds;
    
    /**
     * 最大检索结果数量（覆盖默认配置）
     */
    private Integer maxResults;
    
    /**
     * 相似度阈值（覆盖默认配置）
     */
    private Double similarityThreshold;
}