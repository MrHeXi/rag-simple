package com.rag.knowledgebase.service.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * AI模型信息通用类
 * 
 * 用于统一表示不同AI服务提供商的模型信息。
 * 支持各种模型类型和元数据信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AIModelInfo {
    
    /**
     * 模型名称
     */
    private String name;
    
    /**
     * 模型显示名称
     */
    private String displayName;
    
    /**
     * 模型类型（embedding, completion, chat等）
     */
    private String type;
    
    /**
     * 模型版本
     */
    private String version;
    
    /**
     * 模型描述
     */
    private String description;
    
    /**
     * 模型大小（字节）
     */
    private Long size;
    
    /**
     * 最大上下文长度
     */
    private Integer maxContextLength;
    
    /**
     * 向量维度（仅对嵌入模型有效）
     */
    private Integer vectorDimension;
    
    /**
     * 是否支持流式输出
     */
    private Boolean supportsStreaming;
    
    /**
     * 提供商类型
     */
    private String provider;
    
    /**
     * 模型状态（available, loading, error等）
     */
    private String status;
    
    /**
     * 扩展元数据
     */
    private Map<String, Object> metadata;
    
    /**
     * 创建时间
     */
    private Long createdAt;
    
    /**
     * 最后修改时间
     */
    private Long modifiedAt;
}