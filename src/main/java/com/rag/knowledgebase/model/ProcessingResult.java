package com.rag.knowledgebase.model;

import com.rag.knowledgebase.model.enums.ProcessingStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文档处理结果模型
 * 
 * 表示文档处理操作的结果，包含处理状态和生成的文档片段。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcessingResult {
    
    /**
     * 文档ID
     */
    private String documentId;
    
    /**
     * 处理状态
     */
    private ProcessingStatus status;
    
    /**
     * 生成的文档片段列表
     */
    private List<DocumentChunk> chunks;
    
    /**
     * 提取的文档元数据
     */
    private DocumentMetadata metadata;
    
    /**
     * 处理开始时间
     */
    private LocalDateTime startTime;
    
    /**
     * 处理结束时间
     */
    private LocalDateTime endTime;
    
    /**
     * 错误信息（如果处理失败）
     */
    private String errorMessage;
    
    /**
     * 处理的总字符数
     */
    private int totalCharacters;
    
    /**
     * 生成的片段数量
     */
    private int chunkCount;
    
    /**
     * 是否成功
     */
    public boolean isSuccess() {
        return status == ProcessingStatus.COMPLETED;
    }
    
    /**
     * 获取处理耗时（毫秒）
     */
    public long getProcessingTimeMs() {
        if (startTime != null && endTime != null) {
            return java.time.Duration.between(startTime, endTime).toMillis();
        }
        return 0;
    }
}