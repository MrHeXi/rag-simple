package com.rag.knowledgebase.model.enums;

/**
 * 聊天响应类型枚举
 * 
 * 定义WebSocket消息的不同类型，支持流式回答输出。
 */
public enum ResponseType {
    
    /**
     * 部分回答内容（流式输出中的一部分）
     */
    PARTIAL("部分回答"),
    
    /**
     * 完整回答（流式输出结束）
     */
    COMPLETE("完整回答"),
    
    /**
     * 错误信息
     */
    ERROR("错误"),
    
    /**
     * 状态更新（如开始检索、开始生成等）
     */
    STATUS("状态更新");

    private final String description;

    ResponseType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}