package com.rag.knowledgebase.config;

import com.rag.knowledgebase.service.ConfigurationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 配置管理器
 * 
 * 负责配置的生命周期管理，包括配置初始化、定期验证、
 * 配置热重载等功能。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConfigurationManager {
    
    private final RAGConfiguration ragConfiguration;
    private final ConfigurationService configurationService;
    private final ConfigurableEnvironment environment;
    
    private ScheduledExecutorService scheduler;
    private volatile boolean configurationValid = true;
    
    /**
     * 应用启动后初始化配置管理器
     */
    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        log.info("初始化配置管理器");
        
        // 验证初始配置
        validateInitialConfiguration();
        
        // 启动定期配置验证
        startPeriodicValidation();
        
        // 注册配置变更监听器
        registerConfigurationChangeListeners();
        
        log.info("配置管理器初始化完成");
    }
    
    /**
     * 应用关闭时清理资源
     */
    @PreDestroy
    public void cleanup() {
        log.info("清理配置管理器资源");
        
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        log.info("配置管理器资源清理完成");
    }
    
    /**
     * 验证初始配置
     */
    private void validateInitialConfiguration() {
        log.info("验证初始配置");
        
        try {
            ConfigurationService.ConfigurationValidationResult result = configurationService.validateConfiguration();
            
            if (result.isValid()) {
                log.info("初始配置验证通过: {}", ragConfiguration.getConfigurationSummary());
                configurationValid = true;
            } else {
                log.warn("初始配置验证失败: errors={}, warnings={}", 
                        result.getErrors(), result.getWarnings());
                configurationValid = false;
                
                // 尝试修复配置
                attemptConfigurationFix(result);
            }
        } catch (Exception e) {
            log.error("初始配置验证异常", e);
            configurationValid = false;
        }
    }
    
    /**
     * 启动定期配置验证
     */
    private void startPeriodicValidation() {
        scheduler = Executors.newScheduledThreadPool(1, r -> {
            Thread t = new Thread(r, "config-validator");
            t.setDaemon(true);
            return t;
        });
        
        // 每5分钟验证一次配置
        scheduler.scheduleWithFixedDelay(this::performPeriodicValidation, 5, 5, TimeUnit.MINUTES);
        
        log.info("已启动定期配置验证，间隔: 5分钟");
    }
    
    /**
     * 执行定期配置验证
     */
    private void performPeriodicValidation() {
        try {
            log.debug("执行定期配置验证");
            
            ConfigurationService.ConfigurationValidationResult result = configurationService.validateConfiguration();
            
            boolean previousValid = configurationValid;
            configurationValid = result.isValid();
            
            if (!configurationValid) {
                log.warn("定期配置验证失败: errors={}, warnings={}", 
                        result.getErrors(), result.getWarnings());
                
                if (previousValid) {
                    // 配置状态从有效变为无效，发出警告
                    log.error("配置状态变为无效，可能影响系统功能");
                }
            } else if (!previousValid) {
                // 配置状态从无效变为有效
                log.info("配置状态已恢复正常");
            }
            
        } catch (Exception e) {
            log.error("定期配置验证异常", e);
            configurationValid = false;
        }
    }
    
    /**
     * 注册配置变更监听器
     */
    private void registerConfigurationChangeListeners() {
        // 这里可以注册更多的配置变更监听器
        log.debug("注册配置变更监听器");
    }
    
    /**
     * 尝试修复配置问题
     */
    private void attemptConfigurationFix(ConfigurationService.ConfigurationValidationResult result) {
        log.info("尝试自动修复配置问题");
        
        boolean fixed = false;
        
        // 检查并修复模型可用性问题
        if (result.getWarnings().stream().anyMatch(w -> w.contains("嵌入模型不可用"))) {
            log.info("尝试切换到默认嵌入模型");
            try {
                configurationService.switchEmbeddingModel("nomic-embed-text");
                fixed = true;
            } catch (Exception e) {
                log.warn("切换默认嵌入模型失败", e);
            }
        }
        
        if (result.getWarnings().stream().anyMatch(w -> w.contains("LLM模型不可用"))) {
            log.info("尝试切换到默认LLM模型");
            try {
                configurationService.switchLlmModel("deepseek-r1:1.5b");
                fixed = true;
            } catch (Exception e) {
                log.warn("切换默认LLM模型失败", e);
            }
        }
        
        if (result.getWarnings().stream().anyMatch(w -> w.contains("向量数据库不可用"))) {
            log.info("尝试切换到H2+Lucene数据库");
            try {
                configurationService.switchVectorDatabase("h2-lucene");
                fixed = true;
            } catch (Exception e) {
                log.warn("切换H2+Lucene数据库失败", e);
            }
        }
        
        if (fixed) {
            log.info("配置修复完成，重新验证");
            validateInitialConfiguration();
        } else {
            log.warn("无法自动修复配置问题，请手动检查");
        }
    }
    
    /**
     * 动态更新环境属性
     */
    public void updateEnvironmentProperty(String key, Object value) {
        log.info("动态更新环境属性: {}={}", key, value);
        
        try {
            // 创建新的属性源
            Map<String, Object> dynamicProperties = new HashMap<>();
            dynamicProperties.put(key, value);
            
            MapPropertySource dynamicPropertySource = new MapPropertySource("dynamic-config", dynamicProperties);
            
            // 添加到环境中（优先级最高）
            environment.getPropertySources().addFirst(dynamicPropertySource);
            
            log.info("环境属性更新成功: {}={}", key, value);
            
        } catch (Exception e) {
            log.error("环境属性更新失败: {}={}", key, value, e);
            throw new RuntimeException("环境属性更新失败", e);
        }
    }
    
    /**
     * 获取配置健康状态
     */
    public ConfigurationHealthStatus getHealthStatus() {
        ConfigurationHealthStatus status = new ConfigurationHealthStatus();
        status.setValid(configurationValid);
        status.setLastValidationTime(System.currentTimeMillis());
        
        try {
            ConfigurationService.ConfigurationValidationResult result = configurationService.validateConfiguration();
            status.setErrorCount(result.getErrors().size());
            status.setWarningCount(result.getWarnings().size());
            status.setErrors(result.getErrors());
            status.setWarnings(result.getWarnings());
        } catch (Exception e) {
            status.setValid(false);
            status.setErrors(java.util.List.of("配置验证异常: " + e.getMessage()));
        }
        
        return status;
    }
    
    /**
     * 强制重新加载配置
     */
    public void forceReloadConfiguration() {
        log.info("强制重新加载配置");
        
        try {
            // 重新验证配置
            validateInitialConfiguration();
            
            // 触发配置变更事件
            ragConfiguration.init();
            
            log.info("配置重新加载完成");
            
        } catch (Exception e) {
            log.error("配置重新加载失败", e);
            throw new RuntimeException("配置重新加载失败", e);
        }
    }
    
    /**
     * 配置健康状态类
     */
    public static class ConfigurationHealthStatus {
        private boolean valid;
        private long lastValidationTime;
        private int errorCount;
        private int warningCount;
        private java.util.List<String> errors;
        private java.util.List<String> warnings;
        
        // Getters and Setters
        public boolean isValid() { return valid; }
        public void setValid(boolean valid) { this.valid = valid; }
        public long getLastValidationTime() { return lastValidationTime; }
        public void setLastValidationTime(long lastValidationTime) { this.lastValidationTime = lastValidationTime; }
        public int getErrorCount() { return errorCount; }
        public void setErrorCount(int errorCount) { this.errorCount = errorCount; }
        public int getWarningCount() { return warningCount; }
        public void setWarningCount(int warningCount) { this.warningCount = warningCount; }
        public java.util.List<String> getErrors() { return errors; }
        public void setErrors(java.util.List<String> errors) { this.errors = errors; }
        public java.util.List<String> getWarnings() { return warnings; }
        public void setWarnings(java.util.List<String> warnings) { this.warnings = warnings; }
    }
}