package com.rag.knowledgebase.model;

import com.rag.knowledgebase.model.enums.ProcessingStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 文件上传响应模型
 * 
 * 表示文件上传操作的响应结果。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UploadResponse {
    
    /**
     * 文档ID
     */
    private String documentId;
    
    /**
     * 文件名
     */
    private String filename;
    
    /**
     * 文件大小
     */
    private long fileSize;
    
    /**
     * 上传状态
     */
    private ProcessingStatus status;
    
    /**
     * 上传时间
     */
    private LocalDateTime uploadTime;
    
    /**
     * 成功标志
     */
    private boolean success;
    
    /**
     * 消息
     */
    private String message;
    
    /**
     * 错误代码（如果有）
     */
    private String errorCode;
    
    /**
     * 预估处理时间（秒）
     */
    private int estimatedProcessingTime;
    
    /**
     * 生成的文档片段数量
     */
    private int chunkCount;
    
    /**
     * 实际处理时间（毫秒）
     */
    private long processingTimeMs;
}