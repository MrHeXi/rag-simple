package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文档去重检测结果
 * 
 * 包含文档的重复检测信息，包括是否重复、已存在的文档信息等。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeduplicationResult {
    
    /**
     * 文件名
     */
    private String filename;
    
    /**
     * 文件大小（字节）
     */
    private long fileSize;
    
    /**
     * 文件校验和
     */
    private String checksum;
    
    /**
     * 是否重复
     */
    private boolean isDuplicate;
    
    /**
     * 已存在的文档（如果重复）
     */
    private DocumentMetadata existingDocument;
    
    /**
     * 是否在当前批次中重复
     */
    private boolean isDuplicateInBatch;
    
    /**
     * 错误信息（如果检测失败）
     */
    private String errorMessage;
    
    /**
     * 检查是否成功
     * 
     * @return 如果没有错误信息则表示成功
     */
    public boolean isSuccess() {
        return errorMessage == null || errorMessage.trim().isEmpty();
    }
    
    /**
     * 获取重复类型描述
     * 
     * @return 重复类型的文字描述
     */
    public String getDuplicateTypeDescription() {
        if (!isDuplicate) {
            return "无重复";
        }
        
        if (existingDocument != null && isDuplicateInBatch) {
            return "数据库重复且批次内重复";
        } else if (existingDocument != null) {
            return "数据库重复";
        } else if (isDuplicateInBatch) {
            return "批次内重复";
        } else {
            return "重复";
        }
    }
    
    /**
     * 获取已存在文档的ID
     * 
     * @return 已存在文档的ID，如果不存在则返回null
     */
    public String getExistingDocumentId() {
        return existingDocument != null ? existingDocument.getId() : null;
    }
    
    /**
     * 获取已存在文档的文件名
     * 
     * @return 已存在文档的文件名，如果不存在则返回null
     */
    public String getExistingDocumentFilename() {
        return existingDocument != null ? existingDocument.getFilename() : null;
    }
    
    /**
     * 获取已存在文档的上传时间
     * 
     * @return 已存在文档的上传时间，如果不存在则返回null
     */
    public java.time.LocalDateTime getExistingDocumentUploadTime() {
        return existingDocument != null ? existingDocument.getUploadTime() : null;
    }
}