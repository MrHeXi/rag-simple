package com.rag.knowledgebase.exception;

import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.Getter;

/**
 * RAG系统基础异常类
 * 
 * 所有RAG系统相关异常的基类，包含错误代码和用户友好的错误信息。
 */
@Getter
public class RAGException extends RuntimeException {
    
    /**
     * 错误代码
     */
    private final ErrorCode errorCode;
    
    /**
     * 用户友好的错误信息
     */
    private final String userMessage;
    
    /**
     * 构造函数
     * 
     * @param errorCode 错误代码
     */
    public RAGException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
        this.userMessage = errorCode.getMessage();
    }
    
    /**
     * 构造函数
     * 
     * @param errorCode 错误代码
     * @param userMessage 用户友好的错误信息
     */
    public RAGException(ErrorCode errorCode, String userMessage) {
        super(userMessage);
        this.errorCode = errorCode;
        this.userMessage = userMessage;
    }
    
    /**
     * 构造函数
     * 
     * @param errorCode 错误代码
     * @param userMessage 用户友好的错误信息
     * @param cause 原始异常
     */
    public RAGException(ErrorCode errorCode, String userMessage, Throwable cause) {
        super(userMessage, cause);
        this.errorCode = errorCode;
        this.userMessage = userMessage;
    }
    
    /**
     * 构造函数
     * 
     * @param errorCode 错误代码
     * @param cause 原始异常
     */
    public RAGException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.getMessage(), cause);
        this.errorCode = errorCode;
        this.userMessage = errorCode.getMessage();
    }
}