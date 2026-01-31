package com.rag.knowledgebase.model.enums;

/**
 * 文档处理状态枚举
 * 
 * 定义文档从上传到完成向量化的各个处理阶段状态。
 */
public enum ProcessingStatus {
    
    /**
     * 已上传，等待处理
     */
    UPLOADED("已上传"),
    
    /**
     * 正在解析文档内容
     */
    PARSING("解析中"),
    
    /**
     * 正在进行文档切片
     */
    CHUNKING("切片中"),
    
    /**
     * 正在生成向量
     */
    VECTORIZING("向量化中"),
    
    /**
     * 正在存储到向量数据库
     */
    STORING("存储中"),
    
    /**
     * 处理完成
     */
    COMPLETED("已完成"),
    
    /**
     * 处理失败
     */
    FAILED("处理失败");

    private final String description;

    ProcessingStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}