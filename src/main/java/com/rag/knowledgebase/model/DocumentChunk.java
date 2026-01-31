package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 文档片段模型
 * 
 * 表示经过切片处理的文档块，包含文本内容和位置信息。
 * 每个片段将被向量化并存储到向量数据库中。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentChunk {
    
    /**
     * 片段唯一标识符
     */
    private String id;
    
    /**
     * 所属文档ID
     */
    private String documentId;
    
    /**
     * 片段文本内容
     */
    private String content;
    
    /**
     * 片段在文档中的索引（从0开始）
     */
    private int chunkIndex;
    
    /**
     * 片段在原文档中的起始位置
     */
    private int startPosition;
    
    /**
     * 片段在原文档中的结束位置
     */
    private int endPosition;
    
    /**
     * 片段元数据（如页码、章节信息等）
     */
    private Map<String, Object> metadata;
    
    /**
     * 片段标题（如果有）
     */
    private String title;
    
    /**
     * 片段类型（如正文、标题、表格等）
     */
    private String type;
    
    /**
     * 片段重要性评分
     */
    private double importance;
}