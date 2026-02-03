package com.rag.knowledgebase.service.ai;

import reactor.core.publisher.Flux;

import java.util.List;

/**
 * AI模型服务抽象接口
 * 
 * 定义了AI模型服务的通用接口，支持多种AI模型提供商的统一调用。
 * 包括文本嵌入生成、文本生成、模型可用性检查等核心功能。
 * 
 * 支持的提供商：
 * - Ollama (本地模型)
 * - OpenAI (GPT系列)
 * - Anthropic (Claude系列)
 * - 阿里云通义千问
 * - 百度文心一言
 * - 其他兼容OpenAI API的提供商
 */
public interface AIModelService {
    
    /**
     * 生成文本的嵌入向量
     * 
     * @param text 待嵌入的文本内容
     * @param model 嵌入模型名称，如果为null则使用默认模型
     * @return 嵌入向量列表
     */
    List<Float> generateEmbedding(String text, String model);
    
    /**
     * 生成文本嵌入向量（使用默认模型）
     * 
     * @param text 待嵌入的文本内容
     * @return 嵌入向量列表
     */
    default List<Float> generateEmbedding(String text) {
        return generateEmbedding(text, null);
    }
    
    /**
     * 流式生成文本回答
     * 
     * @param prompt 输入提示词
     * @param model LLM模型名称，如果为null则使用默认模型
     * @return 流式文本响应
     */
    Flux<String> generateCompletion(String prompt, String model);
    
    /**
     * 流式生成文本回答（使用默认模型）
     * 
     * @param prompt 输入提示词
     * @return 流式文本响应
     */
    default Flux<String> generateCompletion(String prompt) {
        return generateCompletion(prompt, null);
    }
    
    /**
     * 检查指定模型是否可用
     * 
     * @param modelName 模型名称
     * @return 模型是否可用
     */
    boolean isModelAvailable(String modelName);
    
    /**
     * 检查AI服务是否可用
     * 
     * @return AI服务是否可用
     */
    boolean isServiceAvailable();
    
    /**
     * 获取所有可用的模型列表
     * 
     * @return 可用模型列表
     */
    List<AIModelInfo> getAvailableModels();
    
    /**
     * 获取AI服务提供商类型
     * 
     * @return 提供商类型（ollama, openai, claude等）
     */
    String getProviderType();
    
    /**
     * 获取服务配置信息
     * 
     * @return 配置信息映射
     */
    java.util.Map<String, Object> getServiceConfig();
}