package com.rag.knowledgebase.model.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Ollama嵌入模型请求对象
 * 
 * 用于向Ollama API发送文本嵌入请求的数据结构。
 * 包含模型名称和待嵌入的文本内容。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OllamaEmbeddingRequest {
    
    /**
     * 嵌入模型名称
     * 例如: "nomic-embed-text"
     */
    @JsonProperty("model")
    private String model;
    
    /**
     * 待嵌入的文本内容
     */
    @JsonProperty("prompt")
    private String prompt;
    
    /**
     * 是否保持模型在内存中
     * 设置为true可以提高后续请求的响应速度
     */
    @JsonProperty("keep_alive")
    @Builder.Default
    private Boolean keepAlive = true;
}