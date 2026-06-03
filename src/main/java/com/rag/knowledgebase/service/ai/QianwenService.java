package com.rag.knowledgebase.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.stream.Collectors;

/**
 * 通义千问API服务实现
 * 
 * 负责与阿里云通义千问API服务进行通信，提供文本嵌入和文本生成功能。
 * 支持通义千问系列模型和文本嵌入模型。
 * 
 * 主要功能：
 * - 文本嵌入向量生成（text-embedding-v1等）
 * - 流式文本生成（qwen-turbo, qwen-plus, qwen-max等）
 * - 模型可用性检查
 * - 错误处理和重试
 */
@Slf4j
@Service("qianwenService")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.ai-provider", havingValue = "qianwen")
public class QianwenService implements AIModelService {
    
    private final RAGConfiguration ragConfig;
    private final WebClient webClient;
    private final QianwenConfiguration qianwenConfig;
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    public QianwenService(RAGConfiguration ragConfig,
                         @Qualifier("qianwenWebClient") WebClient webClient,
                         QianwenConfiguration qianwenConfig) {
        this.ragConfig = ragConfig;
        this.webClient = webClient;
        this.qianwenConfig = qianwenConfig;
    }
    
    @Override
    public List<Float> generateEmbedding(String text, String model) {
        if (text == null || text.trim().isEmpty()) {
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "文本内容不能为空");
        }
        
        String modelName = model != null ? model : qianwenConfig.getDefaultEmbeddingModel();
        log.debug("生成文本嵌入向量，模型: {}, 文本长度: {}", modelName, text.length());
        
        Map<String, Object> request = new HashMap<>();
        request.put("model", modelName);
        
        Map<String, Object> input = new HashMap<>();
        input.put("texts", List.of(text));
        request.put("input", input);
        
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("text_type", "document");
        request.put("parameters", parameters);
        
        try {
            Map<String, Object> response = webClient.post()
                    .uri("/api/v1/services/embeddings/text-embedding/text-embedding")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + qianwenConfig.getApiKey())
                    .header("X-DashScope-Async", "enable")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(qianwenConfig.getTimeout())
                    .retryWhen(Retry.backoff(qianwenConfig.getMaxRetries(), qianwenConfig.getRetryInterval())
                            .filter(this::isRetryableException))
                    .block();
            
            if (response == null || !response.containsKey("output")) {
                throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "通义千问API响应为空");
            }
            
            @SuppressWarnings("unchecked")
            Map<String, Object> output = (Map<String, Object>) response.get("output");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> embeddings = (List<Map<String, Object>>) output.get("embeddings");
            
            if (embeddings == null || embeddings.isEmpty()) {
                throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "通义千问API未返回嵌入向量");
            }
            
            @SuppressWarnings("unchecked")
            List<Double> embedding = (List<Double>) embeddings.get(0).get("embedding");
            List<Float> result = embedding.stream()
                    .map(Double::floatValue)
                    .collect(Collectors.toList());
            
            log.debug("成功生成嵌入向量，维度: {}", result.size());
            return result;
            
        } catch (WebClientResponseException e) {
            log.error("通义千问API调用失败，状态码: {}, 响应: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, 
                    String.format("通义千问嵌入向量生成失败: %s", e.getMessage()));
        } catch (Exception e) {
            log.error("通义千问嵌入向量生成过程中发生异常", e);
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, 
                    String.format("通义千问嵌入向量生成失败: %s", e.getMessage()));
        }
    }
    
    @Override
    public Flux<String> generateCompletion(String prompt, String model) {
        if (prompt == null || prompt.trim().isEmpty()) {
            return Flux.error(new RAGException(ErrorCode.LLM_UNAVAILABLE, "提示词不能为空"));
        }
        
        String modelName = model != null ? model : qianwenConfig.getDefaultLlmModel();
        log.debug("开始流式文本生成，模型: {}, 提示词长度: {}", modelName, prompt.length());
        
        Map<String, Object> request = new HashMap<>();
        request.put("model", modelName);
        
        Map<String, Object> input = new HashMap<>();
        input.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        request.put("input", input);
        
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("result_format", "message");
        parameters.put("incremental_output", true);
        parameters.put("temperature", ragConfig.getTemperature());
        parameters.put("max_tokens", ragConfig.getMaxTokens());
        request.put("parameters", parameters);
        
        return webClient.post()
                .uri("/api/v1/services/aigc/text-generation/generation")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + qianwenConfig.getApiKey())
                .header("X-DashScope-SSE", "enable")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(qianwenConfig.getReadTimeout())
                .retryWhen(Retry.backoff(qianwenConfig.getMaxRetries(), qianwenConfig.getRetryInterval())
                        .filter(this::isRetryableException))
                .map(this::extractContentFromSSE)
                .filter(content -> content != null && !content.isEmpty())
                .doOnNext(response -> log.trace("接收到通义千问流式响应片段: {}", response))
                .doOnComplete(() -> log.debug("通义千问流式文本生成完成"))
                .onErrorMap(WebClientResponseException.class, e -> {
                    log.error("通义千问API调用失败，状态码: {}, 响应: {}", e.getStatusCode(), e.getResponseBodyAsString());
                    return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                            String.format("通义千问文本生成失败: %s", e.getMessage()));
                })
                .onErrorMap(Exception.class, e -> {
                    if (e instanceof RAGException) {
                        return e;
                    }
                    log.error("通义千问文本生成过程中发生异常", e);
                    return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                            String.format("通义千问文本生成失败: %s", e.getMessage()));
                });
    }
    
    @Override
    public boolean isModelAvailable(String modelName) {
        if (modelName == null || modelName.trim().isEmpty()) {
            return false;
        }
        
        log.debug("检查通义千问模型可用性: {}", modelName);
        
        // 通义千问没有直接的模型列表API，我们通过已知的模型列表来检查
        List<String> availableModels = List.of(
            "qwen-turbo", "qwen-plus", "qwen-max", "qwen-max-1201", "qwen-max-longcontext",
            "text-embedding-v1", "text-embedding-v2", "text-embedding-async-v1", "text-embedding-async-v2"
        );
        
        boolean available = availableModels.contains(modelName);
        log.debug("通义千问模型 {} 可用性检查结果: {}", modelName, available);
        return available;
    }
    
    @Override
    public boolean isServiceAvailable() {
        log.debug("检查通义千问服务可用性");
        
        try {
            // 使用一个简单的请求来检查服务可用性
            Map<String, Object> testRequest = new HashMap<>();
            testRequest.put("model", "qwen-turbo");
            
            Map<String, Object> input = new HashMap<>();
            input.put("messages", List.of(Map.of("role", "user", "content", "test")));
            testRequest.put("input", input);
            
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("result_format", "message");
            parameters.put("max_tokens", 1);
            testRequest.put("parameters", parameters);
            
            webClient.post()
                    .uri("/api/v1/services/aigc/text-generation/generation")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + qianwenConfig.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(testRequest)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(qianwenConfig.getConnectTimeout())
                    .block();
            
            log.debug("通义千问服务可用");
            return true;
            
        } catch (Exception e) {
            log.error("通义千问服务不可用", e);
            return false;
        }
    }
    
    @Override
    public List<AIModelInfo> getAvailableModels() {
        log.debug("获取通义千问可用模型列表");
        
        // 通义千问的可用模型列表（基于官方文档）
        List<AIModelInfo> models = List.of(
            // 文本生成模型
            createModelInfo("qwen-turbo", "通义千问-Turbo", "chat", "高性价比的通用模型"),
            createModelInfo("qwen-plus", "通义千问-Plus", "chat", "平衡性能和成本的模型"),
            createModelInfo("qwen-max", "通义千问-Max", "chat", "最强性能的旗舰模型"),
            createModelInfo("qwen-max-1201", "通义千问-Max-1201", "chat", "2024年12月版本的Max模型"),
            createModelInfo("qwen-max-longcontext", "通义千问-Max长上下文", "chat", "支持长上下文的Max模型"),
            
            // 嵌入模型
            createModelInfo("text-embedding-v1", "文本嵌入-V1", "embedding", "通用文本嵌入模型"),
            createModelInfo("text-embedding-v2", "文本嵌入-V2", "embedding", "增强版文本嵌入模型"),
            createModelInfo("text-embedding-async-v1", "异步文本嵌入-V1", "embedding", "异步处理的嵌入模型"),
            createModelInfo("text-embedding-async-v2", "异步文本嵌入-V2", "embedding", "异步处理的增强版嵌入模型")
        );
        
        log.debug("获取到 {} 个通义千问可用模型", models.size());
        return models;
    }
    
    @Override
    public String getProviderType() {
        return "qianwen";
    }
    
    @Override
    public Map<String, Object> getServiceConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("provider", "qianwen");
        config.put("baseUrl", qianwenConfig.getBaseUrl());
        config.put("timeout", qianwenConfig.getTimeout().toString());
        config.put("maxRetries", qianwenConfig.getMaxRetries());
        config.put("defaultEmbeddingModel", qianwenConfig.getDefaultEmbeddingModel());
        config.put("defaultLlmModel", qianwenConfig.getDefaultLlmModel());
        config.put("hasApiKey", qianwenConfig.getApiKey() != null && !qianwenConfig.getApiKey().isEmpty());
        config.put("apiVersion", qianwenConfig.getApiVersion());
        return config;
    }
    
    /**
     * 创建AI模型信息
     */
    private AIModelInfo createModelInfo(String name, String displayName, String type, String description) {
        return AIModelInfo.builder()
                .name(name)
                .displayName(displayName)
                .type(type)
                .description(description)
                .provider("qianwen")
                .status("available")
                .supportsStreaming(type.equals("chat"))
                .createdAt(System.currentTimeMillis())
                .modifiedAt(System.currentTimeMillis())
                .build();
    }
    
    /**
     * 从SSE流中提取内容
     */
    private String extractContentFromSSE(String sseData) {
        if (sseData == null || sseData.trim().isEmpty()) {
            return null;
        }
        
        try {
            // 处理SSE格式的数据
            if (sseData.startsWith("data: ")) {
                String jsonData = sseData.substring(6).trim();
                if ("[DONE]".equals(jsonData) || jsonData.isEmpty()) {
                    return null;
                }
                
                JsonNode jsonNode = objectMapper.readTree(jsonData);
                JsonNode output = jsonNode.get("output");
                if (output != null) {
                    JsonNode choices = output.get("choices");
                    if (choices != null && choices.isArray() && choices.size() > 0) {
                        JsonNode message = choices.get(0).get("message");
                        if (message != null) {
                            JsonNode content = message.get("content");
                            if (content != null) {
                                return content.asText();
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析通义千问SSE数据失败: {}", sseData, e);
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