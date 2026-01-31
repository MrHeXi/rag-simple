package com.rag.knowledgebase.model.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Ollama嵌入模型响应对象
 * 
 * 接收Ollama API返回的文本嵌入结果。
 * 包含生成的向量表示和相关元数据。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OllamaEmbeddingResponse {
    
    /**
     * 生成的嵌入向量
     * 浮点数数组表示文本的向量化表示
     */
    @JsonProperty("embedding")
    private List<Float> embedding;
    
    /**
     * 使用的模型名称
     */
    @JsonProperty("model")
    private String model;
    
    /**
     * 处理的文本内容
     */
    @JsonProperty("prompt")
    private String prompt;
    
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
}