package com.rag.knowledgebase.model.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Ollama文本生成响应对象
 * 
 * 接收Ollama API返回的文本生成结果。
 * 支持流式和非流式两种响应模式。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OllamaCompletionResponse {
    
    /**
     * 使用的模型名称
     */
    @JsonProperty("model")
    private String model;
    
    /**
     * 生成的文本内容
     */
    @JsonProperty("response")
    private String response;
    
    /**
     * 是否为流式响应的最后一个片段
     */
    @JsonProperty("done")
    private Boolean done;
    
    /**
     * 上下文信息（用于对话连续性）
     */
    @JsonProperty("context")
    private int[] context;
    
    /**
     * 响应时间统计信息
     */
    @JsonProperty("total_duration")
    private Long totalDuration;
    
    /**
     * 加载时间统计信息
     */
    @JsonProperty("load_duration")
    private Long loadDuration;
    
    /**
     * 提示处理时间统计信息
     */
    @JsonProperty("prompt_eval_duration")
    private Long promptEvalDuration;
    
    /**
     * 提示处理的token数量
     */
    @JsonProperty("prompt_eval_count")
    private Integer promptEvalCount;
    
    /**
     * 生成处理时间统计信息
     */
    @JsonProperty("eval_duration")
    private Long evalDuration;
    
    /**
     * 生成的token数量
     */
    @JsonProperty("eval_count")
    private Integer evalCount;
}