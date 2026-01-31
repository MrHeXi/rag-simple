package com.rag.knowledgebase.model.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Ollama模型信息对象
 * 
 * 表示Ollama中可用模型的详细信息。
 * 用于模型可用性检查和模型管理。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OllamaModelInfo {
    
    /**
     * 模型名称
     */
    @JsonProperty("name")
    private String name;
    
    /**
     * 模型大小（字节）
     */
    @JsonProperty("size")
    private Long size;
    
    /**
     * 模型摘要信息
     */
    @JsonProperty("digest")
    private String digest;
    
    /**
     * 模型修改时间
     */
    @JsonProperty("modified_at")
    private LocalDateTime modifiedAt;
    
    /**
     * 模型详细信息
     */
    @JsonProperty("details")
    private ModelDetails details;
    
    /**
     * 模型详细信息内部类
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ModelDetails {
        
        /**
         * 模型格式
         */
        @JsonProperty("format")
        private String format;
        
        /**
         * 模型系列
         */
        @JsonProperty("family")
        private String family;
        
        /**
         * 参数数量
         */
        @JsonProperty("parameter_size")
        private String parameterSize;
        
        /**
         * 量化级别
         */
        @JsonProperty("quantization_level")
        private String quantizationLevel;
    }
}