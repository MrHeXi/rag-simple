package com.rag.knowledgebase.service.ai;

import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * AI服务工厂
 * 
 * 负责根据配置创建和管理不同的AI服务实例。
 * 支持动态切换AI服务提供商。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AIServiceFactory {
    
    private final ApplicationContext applicationContext;
    private final RAGConfiguration ragConfiguration;
    
    // 缓存AI服务实例
    private final Map<String, AIModelService> serviceCache = new HashMap<>();
    
    /**
     * 获取当前配置的AI服务实例
     * 
     * @return AI服务实例
     */
    public AIModelService getAIService() {
        String provider = ragConfiguration.getAiProvider();
        return getAIService(provider);
    }
    
    /**
     * 根据提供商类型获取AI服务实例
     * 
     * @param provider 提供商类型（ollama, openai, claude等）
     * @return AI服务实例
     */
    public AIModelService getAIService(String provider) {
        if (provider == null || provider.trim().isEmpty()) {
            provider = "ollama"; // 默认使用Ollama
        }
        
        // 从缓存中获取
        AIModelService cachedService = serviceCache.get(provider);
        if (cachedService != null) {
            return cachedService;
        }
        
        // 创建新的服务实例
        AIModelService service = createAIService(provider);
        serviceCache.put(provider, service);
        
        log.info("创建AI服务实例: {}", provider);
        return service;
    }
    
    /**
     * 检查指定提供商是否可用
     * 
     * @param provider 提供商类型
     * @return 是否可用
     */
    public boolean isProviderAvailable(String provider) {
        try {
            AIModelService service = getAIService(provider);
            return service.isServiceAvailable();
        } catch (Exception e) {
            log.warn("检查AI服务提供商可用性失败: {}", provider, e);
            return false;
        }
    }
    
    /**
     * 获取所有支持的提供商列表
     * 
     * @return 提供商列表
     */
    public Map<String, Boolean> getSupportedProviders() {
        Map<String, Boolean> providers = new HashMap<>();
        
        // 检查各个提供商的可用性
        providers.put("ollama", isProviderAvailable("ollama"));
        providers.put("openai", isProviderAvailable("openai"));
        providers.put("qianwen", isProviderAvailable("qianwen"));
        providers.put("claude", isProviderAvailable("claude"));
        
        return providers;
    }
    
    /**
     * 清理服务缓存
     */
    public void clearCache() {
        serviceCache.clear();
        log.info("清理AI服务缓存");
    }
    
    /**
     * 重新加载指定提供商的服务
     * 
     * @param provider 提供商类型
     */
    public void reloadService(String provider) {
        serviceCache.remove(provider);
        log.info("重新加载AI服务: {}", provider);
    }
    
    /**
     * 创建AI服务实例
     */
    private AIModelService createAIService(String provider) {
        switch (provider.toLowerCase()) {
            case "ollama":
                return getServiceBean("ollamaService");
                
            case "openai":
                return getServiceBean("openaiService");
                
            case "qianwen":
                return getServiceBean("qianwenService");
                
            case "claude":
                return getServiceBean("claudeService");
                
            default:
                throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                        String.format("不支持的AI服务提供商: %s", provider));
        }
    }
    
    /**
     * 从Spring容器中获取服务Bean
     */
    private AIModelService getServiceBean(String beanName) {
        try {
            return applicationContext.getBean(beanName, AIModelService.class);
        } catch (Exception e) {
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    String.format("无法获取AI服务Bean: %s, 错误: %s", beanName, e.getMessage()));
        }
    }
}