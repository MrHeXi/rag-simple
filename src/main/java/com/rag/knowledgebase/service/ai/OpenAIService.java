package com.rag.knowledgebase.service.ai;

import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI API服务实现
 * 
 * 负责与OpenAI API服务进行通信，提供文本嵌入和文本生成功能。
 * 支持GPT系列模型和text-embedding系列模型。
 * 
 * 主要功能：
 * - 文本嵌入向量生成（text-embedding-ada-002等）
 * - 流式文本生成（GPT-3.5-turbo, GPT-4等）
 * - 模型可用性检查
 * - 错误处理和重试
 */
@Slf4j
@Service("openaiService")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.ai-provider", havingValue = "openai")
public class OpenAIService implements AIModelService {
    
    private final RAGConfiguration ragConfig;
    private final WebClient webClient;
    private final OpenAIConfiguration openaiConfig;
    
    public OpenAIService(RAGConfiguration ragConfig,
                        @Qualifier("openaiWebClient") WebClient webClient,
                        OpenAIConfiguration openaiConfig) {
        this.ragConfig = ragConfig;
        this.webClient = webClient;
        this.openaiConfig = openaiConfig;
    }
    
    @Override
    public List<Float> generateEmbedding(String text, String model) {
        if (text == null || text.trim().isEmpty()) {
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "文本内容不能为空");
        }
        
        String modelName = model != null ? model : openaiConfig.getDefaultEmbeddingModel();
        log.debug("生成文本嵌入向量，模型: {}, 文本长度: {}", modelName, text.length());
        
        Map<String, Object> request = new HashMap<>();
        request.put("model", modelName);
        request.put("input", text);
        
        try {
            Map<String, Object> response = webClient.post()
                    .uri("/v1/embeddings")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + openaiConfig.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(openaiConfig.getTimeout())
                    .retryWhen(Retry.backoff(openaiConfig.getMaxRetries(), openaiConfig.getRetryInterval())
                            .filter(this::isRetryableException))
                    .block();
            
            if (response == null || !response.containsKey("data")) {
                throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "OpenAI API响应为空");
            }
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> data = (List<Map<String, Object>>) response.get("data");
            if (data.isEmpty()) {
                throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "OpenAI API未返回嵌入向量");
            }
            
            @SuppressWarnings("unchecked")
            List<Double> embedding = (List<Double>) data.get(0).get("embedding");
            List<Float> result = embedding.stream()
                    .map(Double::floatValue)
                    .toList();
            
            log.debug("成功生成嵌入向量，维度: {}", result.size());
            return result;
            
        } catch (WebClientResponseException e) {
            log.error("OpenAI API调用失败，状态码: {}, 响应: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, 
                    String.format("OpenAI嵌入向量生成失败: %s", e.getMessage()));
        } catch (Exception e) {
            log.error("OpenAI嵌入向量生成过程中发生异常", e);
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, 
                    String.format("OpenAI嵌入向量生成失败: %s", e.getMessage()));
        }
    }
    
    @Override
    public Flux<String> generateCompletion(String prompt, String model) {
        if (prompt == null || prompt.trim().isEmpty()) {
            return Flux.error(new RAGException(ErrorCode.LLM_UNAVAILABLE, "提示词不能为空"));
        }
        
        String modelName = model != null ? model : openaiConfig.getDefaultLlmModel();
        log.debug("开始流式文本生成，模型: {}, 提示词长度: {}", modelName, prompt.length());
        
        Map<String, Object> request = new HashMap<>();
        request.put("model", modelName);
        request.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        request.put("stream", true);
        request.put("temperature", ragConfig.getTemperature());
        request.put("max_tokens", ragConfig.getMaxTokens());
        
        return webClient.post()
                .uri("/v1/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + openaiConfig.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(openaiConfig.getReadTimeout())
                .retryWhen(Retry.backoff(openaiConfig.getMaxRetries(), openaiConfig.getRetryInterval())
                        .filter(this::isRetryableException))
                .map(this::extractContentFromSSE)
                .filter(content -> content != null && !content.isEmpty())
                .doOnNext(response -> log.trace("接收到OpenAI流式响应片段: {}", response))
                .doOnComplete(() -> log.debug("OpenAI流式文本生成完成"))
                .onErrorMap(WebClientResponseException.class, e -> {
                    log.error("OpenAI API调用失败，状态码: {}, 响应: {}", e.getStatusCode(), e.getResponseBodyAsString());
                    return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                            String.format("OpenAI文本生成失败: %s", e.getMessage()));
                })
                .onErrorMap(Exception.class, e -> {
                    if (e instanceof RAGException) {
                        return e;
                    }
                    log.error("OpenAI文本生成过程中发生异常", e);
                    return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                            String.format("OpenAI文本生成失败: %s", e.getMessage()));
                });
    }
    
    @Override
    public boolean isModelAvailable(String modelName) {
        if (modelName == null || modelName.trim().isEmpty()) {
            return false;
        }
        
        log.debug("检查OpenAI模型可用性: {}", modelName);
        
        try {
            Map<String, Object> response = webClient.get()
                    .uri("/v1/models")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + openaiConfig.getApiKey())
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(openaiConfig.getConnectTimeout())
                    .block();
            
            if (response == null || !response.containsKey("data")) {
                log.warn("无法获取OpenAI模型列表");
                return false;
            }
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> models = (List<Map<String, Object>>) response.get("data");
            boolean available = models.stream()
                    .anyMatch(model -> modelName.equals(model.get("id")));
            
            log.debug("OpenAI模型 {} 可用性检查结果: {}", modelName, available);
            return available;
            
        } catch (Exception e) {
            log.error("检查OpenAI模型可用性时发生异常: {}", modelName, e);
            return false;
        }
    }
    
    @Override
    public boolean isServiceAvailable() {
        log.debug("检查OpenAI服务可用性");
        
        try {
            webClient.get()
                    .uri("/v1/models")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + openaiConfig.getApiKey())
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(openaiConfig.getConnectTimeout())
                    .block();
            
            log.debug("OpenAI服务可用");
            return true;
            
        } catch (Exception e) {
            log.error("OpenAI服务不可用", e);
            return false;
        }
    }
    
    @Override
    public List<AIModelInfo> getAvailableModels() {
        log.debug("获取OpenAI可用模型列表");
        
        try {
            Map<String, Object> response = webClient.get()
                    .uri("/v1/models")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + openaiConfig.getApiKey())
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(openaiConfig.getTimeout())
                    .block();
            
            if (response == null || !response.containsKey("data")) {
                log.warn("无法获取OpenAI模型列表");
                return List.of();
            }
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> models = (List<Map<String, Object>>) response.get("data");
            
            List<AIModelInfo> modelInfos = models.stream()
                    .map(this::convertToAIModelInfo)
                    .toList();
            
            log.debug("获取到 {} 个OpenAI可用模型", modelInfos.size());
            return modelInfos;
            
        } catch (Exception e) {
            log.error("获取OpenAI模型列表时发生异常", e);
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    String.format("获取OpenAI模型列表失败: %s", e.getMessage()));
        }
    }
    
    @Override
    public String getProviderType() {
        return "openai";
    }
    
    @Override
    public Map<String, Object> getServiceConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("provider", "openai");
        config.put("baseUrl", openaiConfig.getBaseUrl());
        config.put("timeout", openaiConfig.getTimeout().toString());
        config.put("maxRetries", openaiConfig.getMaxRetries());
        config.put("defaultEmbeddingModel", openaiConfig.getDefaultEmbeddingModel());
        config.put("defaultLlmModel", openaiConfig.getDefaultLlmModel());
        config.put("hasApiKey", openaiConfig.getApiKey() != null && !openaiConfig.getApiKey().isEmpty());
        return config;
    }
    
    /**
     * 将OpenAI模型信息转换为通用AI模型信息
     */
    private AIModelInfo convertToAIModelInfo(Map<String, Object> openaiModel) {
        String modelId = (String) openaiModel.get("id");
        Long createdAt = openaiModel.containsKey("created") ? 
                ((Number) openaiModel.get("created")).longValue() * 1000 : System.currentTimeMillis();
        
        return AIModelInfo.builder()
                .name(modelId)
                .displayName(modelId)
                .type(determineModelType(modelId))
                .description("OpenAI模型: " + modelId)
                .provider("openai")
                .status("available")
                .supportsStreaming(true)
                .createdAt(createdAt)
                .modifiedAt(createdAt)
                .build();
    }
    
    /**
     * 根据模型名称判断模型类型
     */
    private String determineModelType(String modelName) {
        if (modelName == null) {
            return "unknown";
        }
        
        String lowerName = modelName.toLowerCase();
        if (lowerName.contains("embedding")) {
            return "embedding";
        } else if (lowerName.contains("gpt") || lowerName.contains("chat")) {
            return "chat";
        } else if (lowerName.contains("davinci") || lowerName.contains("curie") || 
                   lowerName.contains("babbage") || lowerName.contains("ada")) {
            return "completion";
        } else {
            return "completion";
        }
    }
    
    /**
     * 从SSE流中提取内容
     */
    private String extractContentFromSSE(String sseData) {
        if (sseData == null || sseData.trim().isEmpty()) {
            return null;
        }
        
        // 简化的SSE解析，实际实现需要更完整的JSON解析
        if (sseData.startsWith("data: ")) {
            String jsonData = sseData.substring(6).trim();
            if ("[DONE]".equals(jsonData)) {
                return null;
            }
            
            try {
                // 这里需要实际的JSON解析来提取content
                // 简化实现，实际需要使用Jackson或其他JSON库
                if (jsonData.contains("\"content\":")) {
                    int start = jsonData.indexOf("\"content\":\"") + 11;
                    int end = jsonData.indexOf("\"", start);
                    if (start > 10 && end > start) {
                        return jsonData.substring(start, end);
                    }
                }
            } catch (Exception e) {
                log.warn("解析OpenAI SSE数据失败: {}", jsonData, e);
            }
        }
        
        return null;
    }
    
    /**
     * 判断异常是否可重试
     */
    private boolean isRetryableException(Throwable throwable) {
        if (throwable instanceof WebClientResponseException) {
            WebClientResponseException webEx = (WebClientResponseException) throwable;
            int statusCode = webEx.getStatusCode().value();
            
            // 5xx服务器错误和429限流错误可以重试
            return statusCode >= 500 || statusCode == 429;
        }
        
        // 网络连接异常可以重试
        return throwable instanceof java.net.ConnectException ||
               throwable instanceof java.net.SocketTimeoutException ||
               throwable instanceof java.util.concurrent.TimeoutException;
    }
}