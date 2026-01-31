package com.rag.knowledgebase.model;

import com.rag.knowledgebase.model.enums.ResponseType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 聊天响应模型
 * 
 * 表示系统返回给用户的回答，支持流式输出和来源标注。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {
    
    /**
     * 回答内容（可能是部分内容）
     */
    private String answer;
    
    /**
     * 引用来源列表
     */
    private List<Citation> citations;
    
    /**
     * 会话ID
     */
    private String sessionId;
    
    /**
     * 响应类型（部分、完整、错误等）
     */
    private ResponseType type;
    
    /**
     * 响应时间戳
     */
    private LocalDateTime timestamp;
    
    /**
     * 错误信息（如果有）
     */
    private String errorMessage;
    
    /**
     * 错误代码（如果有）
     */
    private String errorCode;
    
    /**
     * 处理耗时（毫秒）
     */
    private long processingTime;
    
    /**
     * 检索到的相关文档数量
     */
    private int retrievedDocuments;
    
    /**
     * 使用的模型信息
     */
    private String modelInfo;
}