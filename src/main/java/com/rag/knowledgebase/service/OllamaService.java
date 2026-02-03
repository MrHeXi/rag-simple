package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.OllamaConfiguration;
import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;
import com.rag.knowledgebase.model.ollama.*;
import com.rag.knowledgebase.service.ai.AIModelInfo;
import com.rag.knowledgebase.service.ai.AIModelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Ollama集成服务
 * 
 * 负责与本地Ollama API服务进行通信，提供文本嵌入和文本生成功能。
 * 实现了模型可用性检查、错误处理和重试机制。
 * 
 * 主要功能：
 * - 文本嵌入向量生成
 * - 流式文本生成
 * - 模型可用性检查
 * - 错误处理和重试
 */
@Slf4j
@Service("ollamaService")
@RequiredArgsConstructor
public class OllamaService implements AIModelService {
    
    private final OllamaConfiguration ollamaConfig;
    private final RAGConfiguration ragConfig;
    private final WebClient webClient;
    
    public OllamaService(OllamaConfiguration ollamaConfig, 
                        RAGConfiguration ragConfig,
                        @Qualifier("ollamaWebClient") WebClient webClient) {
        this.ollamaConfig = ollamaConfig;
        this.ragConfig = ragConfig;
        this.webClient = webClient;
    }
    
    /**
     * 生成文本的嵌入向量
     * 
     * @param text 待嵌入的文本内容
     * @param model 嵌入模型名称，如果为null则使用配置中的默认模型
     * @return 嵌入向量列表
     * @throws RAGException 当嵌入生成失败时抛出
     */
    public List<Float> generateEmbedding(String text, String model) {
        if (text == null || text.trim().isEmpty()) {
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "文本内容不能为空");
        }
        
        String modelName = model != null ? model : ragConfig.getEmbeddingModel();
        log.debug("生成文本嵌入向量，模型: {}, 文本长度: {}", modelName, text.length());
        
        OllamaEmbeddingRequest request = OllamaEmbeddingRequest.builder()
                .model(modelName)
                .prompt(text)
                .keepAlive(true)
                .build();
        
        try {
            OllamaEmbeddingResponse response = webClient.post()
                    .uri("/api/embeddings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(OllamaEmbeddingResponse.class)
                    .timeout(ollamaConfig.getTimeout())
                    .retryWhen(Retry.backoff(ollamaConfig.getMaxRetries(), ollamaConfig.getRetryInterval())
                            .filter(this::isRetryableException))
                    .block();
            
            if (response == null || response.getEmbedding() == null || response.getEmbedding().isEmpty()) {
                throw new RAGException(ErrorCode.VECTORIZATION_FAILED, "嵌入向量生成失败，响应为空");
            }
            
            log.debug("成功生成嵌入向量，维度: {}", response.getEmbedding().size());
            return response.getEmbedding();
            
        } catch (WebClientResponseException e) {
            log.error("Ollama API调用失败，状态码: {}, 响应: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, 
                    String.format("嵌入向量生成失败: %s", e.getMessage()));
        } catch (Exception e) {
            log.error("嵌入向量生成过程中发生异常", e);
            throw new RAGException(ErrorCode.VECTORIZATION_FAILED, 
                    String.format("嵌入向量生成失败: %s", e.getMessage()));
        }
    }
    
    /**
     * 生成文本嵌入向量（使用默认模型）
     * 
     * @param text 待嵌入的文本内容
     * @return 嵌入向量列表
     */
    public List<Float> generateEmbedding(String text) {
        return generateEmbedding(text, null);
    }
    
    /**
     * 流式生成文本回答
     * 
     * @param prompt 输入提示词
     * @param model LLM模型名称，如果为null则使用配置中的默认模型
     * @return 流式文本响应
     * @throws RAGException 当文本生成失败时抛出
     */
    public Flux<String> generateCompletion(String prompt, String model) {
        if (prompt == null || prompt.trim().isEmpty()) {
            return Flux.error(new RAGException(ErrorCode.LLM_UNAVAILABLE, "提示词不能为空"));
        }
        
        String modelName = model != null ? model : ragConfig.getLlmModel();
        log.debug("开始流式文本生成，模型: {}, 提示词长度: {}", modelName, prompt.length());
        
        OllamaCompletionRequest request = OllamaCompletionRequest.builder()
                .model(modelName)
                .prompt(prompt)
                .stream(true)
                .temperature(ragConfig.getTemperature())
                .maxTokens(ragConfig.getMaxTokens())
                .keepAlive(true)
                .build();
        
        return webClient.post()
                .uri("/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToFlux(OllamaCompletionResponse.class)
                .timeout(ollamaConfig.getReadTimeout())
                .retryWhen(Retry.backoff(ollamaConfig.getMaxRetries(), ollamaConfig.getRetryInterval())
                        .filter(this::isRetryableException))
                .map(OllamaCompletionResponse::getResponse)
                .filter(response -> response != null && !response.isEmpty())
                .doOnNext(response -> log.trace("接收到流式响应片段: {}", response))
                .doOnComplete(() -> log.debug("流式文本生成完成"))
                .onErrorMap(WebClientResponseException.class, e -> {
                    log.error("Ollama API调用失败，状态码: {}, 响应: {}", e.getStatusCode(), e.getResponseBodyAsString());
                    return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                            String.format("文本生成失败: %s", e.getMessage()));
                })
                .onErrorMap(Exception.class, e -> {
                    if (e instanceof RAGException) {
                        return e;
                    }
                    log.error("文本生成过程中发生异常", e);
                    return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                            String.format("文本生成失败: %s", e.getMessage()));
                });
    }
    
    /**
     * 流式生成文本回答（使用默认模型）
     * 
     * @param prompt 输入提示词
     * @return 流式文本响应
     */
    public Flux<String> generateCompletion(String prompt) {
        return generateCompletion(prompt, null);
    }
    
    /**
     * 检查指定模型是否可用
     * 
     * @param modelName 模型名称
     * @return 模型是否可用
     */
    public boolean isModelAvailable(String modelName) {
        if (modelName == null || modelName.trim().isEmpty()) {
            return false;
        }
        
        log.debug("检查模型可用性: {}", modelName);
        
        try {
            List<OllamaModelInfo> models = webClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .bodyToFlux(OllamaModelInfo.class)
                    .timeout(ollamaConfig.getConnectTimeout())
                    .collectList()
                    .block();
            
            if (models == null) {
                log.warn("无法获取模型列表");
                return false;
            }
            
            boolean available = models.stream()
                    .anyMatch(model -> modelName.equals(model.getName()));
            
            log.debug("模型 {} 可用性检查结果: {}", modelName, available);
            return available;
            
        } catch (Exception e) {
            log.error("检查模型可用性时发生异常: {}", modelName, e);
            return false;
        }
    }
    
    /**
     * 检查Ollama服务是否可用
     * 
     * @return Ollama服务是否可用
     */
    public boolean isServiceAvailable() {
        log.debug("检查Ollama服务可用性");
        
        try {
            webClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(ollamaConfig.getConnectTimeout())
                    .block();
            
            log.debug("Ollama服务可用");
            return true;
            
        } catch (Exception e) {
            log.error("Ollama服务不可用", e);
            return false;
        }
    }
    
    /**
     * 获取所有可用的模型列表
     * 
     * @return 可用模型列表
     */
    public List<AIModelInfo> getAvailableModels() {
        log.debug("获取可用模型列表");
        
        try {
            List<OllamaModelInfo> ollamaModels = webClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .bodyToFlux(OllamaModelInfo.class)
                    .timeout(ollamaConfig.getTimeout())
                    .collectList()
                    .block();
            
            if (ollamaModels == null) {
                log.warn("无法获取Ollama模型列表");
                return List.of();
            }
            
            // 转换为通用AIModelInfo格式
            List<AIModelInfo> modelInfos = ollamaModels.stream()
                    .map(this::convertToAIModelInfo)
                    .collect(Collectors.toList());
            
            log.debug("获取到 {} 个可用模型", modelInfos.size());
            return modelInfos;
            
        } catch (Exception e) {
            log.error("获取模型列表时发生异常", e);
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    String.format("获取模型列表失败: %s", e.getMessage()));
        }
    }
    
    @Override
    public String getProviderType() {
        return "ollama";
    }
    
    @Override
    public Map<String, Object> getServiceConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("provider", "ollama");
        config.put("baseUrl", ollamaConfig.getBaseUrl());
        config.put("timeout", ollamaConfig.getTimeout().toString());
        config.put("maxRetries", ollamaConfig.getMaxRetries());
        config.put("defaultEmbeddingModel", ragConfig.getEmbeddingModel());
        config.put("defaultLlmModel", ragConfig.getLlmModel());
        return config;
    }
    
    /**
     * 将Ollama模型信息转换为通用AI模型信息
     */
    private AIModelInfo convertToAIModelInfo(OllamaModelInfo ollamaModel) {
        return AIModelInfo.builder()
                .name(ollamaModel.getName())
                .displayName(ollamaModel.getName())
                .type(determineModelType(ollamaModel.getName()))
                .version(ollamaModel.getVersion())
                .description("Ollama本地模型: " + ollamaModel.getName())
                .size(ollamaModel.getSize())
                .provider("ollama")
                .status("available")
                .supportsStreaming(true)
                .createdAt(System.currentTimeMillis())
                .modifiedAt(ollamaModel.getModifiedAt())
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
        if (lowerName.contains("embed") || lowerName.contains("embedding")) {
            return "embedding";
        } else if (lowerName.contains("chat") || lowerName.contains("instruct")) {
            return "chat";
        } else {
            return "completion";
        }
    }
    
    /**
     * 判断异常是否可重试
     * 
     * @param throwable 异常对象
     * @return 是否可重试
     */
    private boolean isRetryableException(Throwable throwable) {
        if (throwable instanceof WebClientResponseException) {
            WebClientResponseException webEx = (WebClientResponseException) throwable;
            HttpStatus status = HttpStatus.resolve(webEx.getStatusCode().value());
            
            // 5xx服务器错误和429限流错误可以重试
            return status != null && (status.is5xxServerError() || status == HttpStatus.TOO_MANY_REQUESTS);
        }
        
        // 网络连接异常可以重试
        return throwable instanceof java.net.ConnectException ||
               throwable instanceof java.net.SocketTimeoutException ||
               throwable instanceof java.util.concurrent.TimeoutException;
    }
}