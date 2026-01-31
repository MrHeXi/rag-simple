package com.rag.knowledgebase.model.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Ollama文本生成请求对象
 * 
 * 用于向Ollama API发送文本生成请求的数据结构。
 * 包含模型名称、提示词和生成参数。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OllamaCompletionRequest {
    
    /**
     * 大语言模型名称
     * 例如: "deepseek-r1:1.5b", "llama3"
     */
    @JsonProperty("model")
    private String model;
    
    /**
     * 输入提示词
     */
    @JsonProperty("prompt")
    private String prompt;
    
    /**
     * 是否启用流式输出
     * 设置为true时，响应将以流的形式返回
     */
    @JsonProperty("stream")
    @Builder.Default
    private Boolean stream = true;
    
    /**
     * 生成参数 - 温度
     * 控制生成文本的随机性，0.0-1.0之间
     */
    @JsonProperty("temperature")
    private Double temperature;
    
    /**
     * 生成参数 - 最大token数
     * 控制生成文本的最大长度
     */
    @JsonProperty("max_tokens")
    private Integer maxTokens;
    
    /**
     * 生成参数 - top_p
     * 核采样参数，控制生成的多样性
     */
    @JsonProperty("top_p")
    private Double topP;
    
    /**
     * 是否保持模型在内存中
     * 设置为true可以提高后续请求的响应速度
     */
    @JsonProperty("keep_alive")
    @Builder.Default
    private Boolean keepAlive = true;
}