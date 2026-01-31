package com.rag.knowledgebase.model;

import com.rag.knowledgebase.model.enums.ProcessingStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 文档元数据模型
 * 
 * 存储上传文档的基本信息和处理状态。
 * 用于跟踪文档的处理进度和管理文档生命周期。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentMetadata {
    
    /**
     * 文档唯一标识符
     */
    private String id;
    
    /**
     * 原始文件名
     */
    private String filename;
    
    /**
     * 文件MIME类型
     */
    private String contentType;
    
    /**
     * 文件大小（字节）
     */
    private long fileSize;
    
    /**
     * 上传时间
     */
    private LocalDateTime uploadTime;
    
    /**
     * 处理状态
     */
    private ProcessingStatus status;
    
    /**
     * 文件校验和（用于去重检测）
     */
    private String checksum;
    
    /**
     * 文档切片总数
     */
    private int totalChunks;
    
    /**
     * 文档标题（从文档内容中提取）
     */
    private String title;
    
    /**
     * 文档摘要
     */
    private String summary;
    
    /**
     * 处理开始时间
     */
    private LocalDateTime processingStartTime;
    
    /**
     * 处理完成时间
     */
    private LocalDateTime processingEndTime;
    
    /**
     * 错误信息（处理失败时）
     */
    private String errorMessage;
}