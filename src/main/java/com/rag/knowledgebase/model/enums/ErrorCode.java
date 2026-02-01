package com.rag.knowledgebase.model.enums;

/**
 * 错误代码枚举
 * 
 * 定义系统中可能出现的各种错误类型，用于统一错误处理和用户反馈。
 */
public enum ErrorCode {
    
    /**
     * 文档解析失败
     */
    DOCUMENT_PARSING_FAILED("DOCUMENT_PARSING_FAILED", "文档解析失败"),
    
    /**
     * 向量化处理失败
     */
    VECTORIZATION_FAILED("VECTORIZATION_FAILED", "向量化处理失败"),
    
    /**
     * 文档检索失败
     */
    RETRIEVAL_FAILED("RETRIEVAL_FAILED", "文档检索失败"),
    
    /**
     * 语言模型不可用
     */
    LLM_UNAVAILABLE("LLM_UNAVAILABLE", "语言模型不可用"),
    
    /**
     * 存储操作失败
     */
    STORAGE_ERROR("STORAGE_ERROR", "存储操作失败"),
    
    /**
     * 不支持的文件格式
     */
    INVALID_FILE_FORMAT("INVALID_FILE_FORMAT", "不支持的文件格式"),
    
    /**
     * 文件大小超出限制
     */
    FILE_SIZE_EXCEEDED("FILE_SIZE_EXCEEDED", "文件大小超出限制"),
    
    /**
     * 文档内容为空
     */
    EMPTY_DOCUMENT("EMPTY_DOCUMENT", "文档内容为空"),
    
    /**
     * 向量数据库连接失败
     */
    VECTOR_DB_CONNECTION_FAILED("VECTOR_DB_CONNECTION_FAILED", "向量数据库连接失败"),
    
    /**
     * Ollama服务不可用
     */
    OLLAMA_SERVICE_UNAVAILABLE("OLLAMA_SERVICE_UNAVAILABLE", "Ollama服务不可用"),
    
    /**
     * 配置错误
     */
    CONFIGURATION_ERROR("CONFIGURATION_ERROR", "配置错误"),
    
    /**
     * 无效配置
     */
    INVALID_CONFIGURATION("INVALID_CONFIGURATION", "无效配置"),
    
    /**
     * 文件验证失败
     */
    FILE_VALIDATION_FAILED("FILE_VALIDATION_FAILED", "文件验证失败"),
    
    /**
     * 文件读取失败
     */
    FILE_READ_ERROR("FILE_READ_ERROR", "文件读取失败"),
    
    /**
     * 数据库操作失败
     */
    DATABASE_ERROR("DATABASE_ERROR", "数据库操作失败"),
    
    /**
     * 网络连接失败
     */
    NETWORK_ERROR("NETWORK_ERROR", "网络连接失败"),
    
    /**
     * 权限不足
     */
    PERMISSION_DENIED("PERMISSION_DENIED", "权限不足"),
    
    /**
     * 资源不存在
     */
    RESOURCE_NOT_FOUND("RESOURCE_NOT_FOUND", "资源不存在"),
    
    /**
     * 无效请求
     */
    INVALID_REQUEST("INVALID_REQUEST", "无效请求"),
    
    /**
     * 请求超时
     */
    REQUEST_TIMEOUT("REQUEST_TIMEOUT", "请求超时"),
    
    /**
     * 未知错误
     */
    UNKNOWN_ERROR("UNKNOWN_ERROR", "未知错误");

    private final String code;
    private final String message;

    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}