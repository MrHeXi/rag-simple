package com.rag.knowledgebase.service.vector;

import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;

/**
 * 向量存储异常类
 * 
 * 用于处理向量存储操作中的各种异常情况，如连接失败、存储错误、检索失败等。
 */
public class VectorStoreException extends RAGException {
    
    public VectorStoreException(String message) {
        super(ErrorCode.STORAGE_ERROR, message);
    }
    
    public VectorStoreException(String message, Throwable cause) {
        super(ErrorCode.STORAGE_ERROR, message, cause);
    }
    
    public VectorStoreException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
    
    public VectorStoreException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }
}