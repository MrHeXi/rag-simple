package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 引用来源模型
 * 
 * 表示回答中引用的文档片段信息，用于来源追踪和溯源。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Citation {
    
    /**
     * 引用的文档ID
     */
    private String documentId;
    
    /**
     * 文档名称
     */
    private String documentName;
    
    /**
     * 引用的文档片段ID
     */
    private String chunkId;
    
    /**
     * 引用的文本内容
     */
    private String content;
    
    /**
     * 在原文档中的起始位置
     */
    private int startPosition;
    
    /**
     * 在原文档中的结束位置
     */
    private int endPosition;
    
    /**
     * 相关性评分
     */
    private float relevanceScore;
    
    /**
     * 页码（如果适用）
     */
    private Integer pageNumber;
    
    /**
     * 章节信息（如果有）
     */
    private String section;
    
    /**
     * 引用在回答中的位置标记
     */
    private String citationMark;
    
    /**
     * 是否为主要引用
     */
    private boolean isPrimary;
}