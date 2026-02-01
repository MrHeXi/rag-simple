package com.rag.knowledgebase.controller;

import com.rag.knowledgebase.config.ConfigurationManager;
import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.service.ConfigurationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 配置管理控制器
 * 
 * 提供RAG系统配置的REST API接口，支持动态配置切换、
 * 配置验证、配置查询等功能。
 */
@Slf4j
@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
public class ConfigurationController {
    
    private final RAGConfiguration ragConfiguration;
    private final ConfigurationService configurationService;
    private final ConfigurationManager configurationManager;
    
    /**
     * 获取当前配置信息
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getCurrentConfiguration() {
        log.debug("获取当前配置信息");
        
        Map<String, Object> config = new HashMap<>();
        config.put("embeddingModel", ragConfiguration.getEmbeddingModel());
        config.put("llmModel", ragConfiguration.getLlmModel());
        config.put("vectorDatabase", ragConfiguration.getVectorDatabase());
        config.put("chunkSize", ragConfiguration.getChunkSize());
        config.put("chunkOverlap", ragConfiguration.getChunkOverlap());
        config.put("maxRetrievalResults", ragConfiguration.getMaxRetrievalResults());
        config.put("similarityThreshold", ragConfiguration.getSimilarityThreshold());
        config.put("maxTokens", ragConfiguration.getMaxTokens());
        config.put("temperature", ragConfiguration.getTemperature());
        config.put("enableHotReload", ragConfiguration.isEnableHotReload());
        config.put("validationMode", ragConfiguration.getValidationMode());
        config.put("summary", ragConfiguration.getConfigurationSummary());
        
        return ResponseEntity.ok(config);
    }
    
    /**
     * 切换嵌入模型
     */
    @PostMapping("/embedding-model")
    public ResponseEntity<Map<String, Object>> switchEmbeddingModel(@RequestBody Map<String, String> request) {
        String modelName = request.get("modelName");
        log.info("接收到嵌入模型切换请求: {}", modelName);
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean success = configurationService.switchEmbeddingModel(modelName);
            response.put("success", success);
            response.put("message", success ? "嵌入模型切换成功" : "嵌入模型切换失败");
            response.put("currentModel", ragConfiguration.getEmbeddingModel());
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "嵌入模型切换失败: " + e.getMessage());
            response.put("currentModel", ragConfiguration.getEmbeddingModel());
            
            return ResponseEntity.badRequest().body(response);
        }
    }
    
    /**
     * 切换LLM模型
     */
    @PostMapping("/llm-model")
    public ResponseEntity<Map<String, Object>> switchLlmModel(@RequestBody Map<String, String> request) {
        String modelName = request.get("modelName");
        log.info("接收到LLM模型切换请求: {}", modelName);
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean success = configurationService.switchLlmModel(modelName);
            response.put("success", success);
            response.put("message", success ? "LLM模型切换成功" : "LLM模型切换失败");
            response.put("currentModel", ragConfiguration.getLlmModel());
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "LLM模型切换失败: " + e.getMessage());
            response.put("currentModel", ragConfiguration.getLlmModel());
            
            return ResponseEntity.badRequest().body(response);
        }
    }
    
    /**
     * 切换向量数据库
     */
    @PostMapping("/vector-database")
    public ResponseEntity<Map<String, Object>> switchVectorDatabase(@RequestBody Map<String, String> request) {
        String databaseType = request.get("databaseType");
        log.info("接收到向量数据库切换请求: {}", databaseType);
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean success = configurationService.switchVectorDatabase(databaseType);
            response.put("success", success);
            response.put("message", success ? "向量数据库切换成功" : "向量数据库切换失败");
            response.put("currentDatabase", ragConfiguration.getVectorDatabase());
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "向量数据库切换失败: " + e.getMessage());
            response.put("currentDatabase", ragConfiguration.getVectorDatabase());
            
            return ResponseEntity.badRequest().body(response);
        }
    }
    
    /**
     * 批量更新配置
     */
    @PostMapping("/batch-update")
    public ResponseEntity<Map<String, Object>> batchUpdateConfiguration(@RequestBody Map<String, Object> configUpdates) {
        log.info("接收到批量配置更新请求: {}", configUpdates);
        
        Map<String, Boolean> results = configurationService.batchUpdateConfiguration(configUpdates);
        
        Map<String, Object> response = new HashMap<>();
        response.put("results", results);
        response.put("totalUpdates", configUpdates.size());
        response.put("successfulUpdates", results.values().stream().mapToInt(b -> b ? 1 : 0).sum());
        response.put("currentConfiguration", getCurrentConfiguration().getBody());
        
        return ResponseEntity.ok(response);
    }
    
    /**
     * 验证当前配置
     */
    @GetMapping("/validate")
    public ResponseEntity<ConfigurationService.ConfigurationValidationResult> validateConfiguration() {
        log.debug("验证当前配置");
        
        ConfigurationService.ConfigurationValidationResult result = configurationService.validateConfiguration();
        
        if (result.isValid()) {
            return ResponseEntity.ok(result);
        } else {
            return ResponseEntity.badRequest().body(result);
        }
    }
    
    /**
     * 获取支持的模型列表
     */
    @GetMapping("/supported-models")
    public ResponseEntity<ConfigurationService.SupportedModelsInfo> getSupportedModels() {
        log.debug("获取支持的模型列表");
        
        ConfigurationService.SupportedModelsInfo info = configurationService.getSupportedModels();
        return ResponseEntity.ok(info);
    }
    
    /**
     * 获取配置变更历史
     */
    @GetMapping("/change-history")
    public ResponseEntity<List<ConfigurationService.ConfigurationChange>> getChangeHistory(
            @RequestParam(required = false) String propertyName) {
        log.debug("获取配置变更历史: propertyName={}", propertyName);
        
        List<ConfigurationService.ConfigurationChange> history = configurationService.getChangeHistory(propertyName);
        return ResponseEntity.ok(history);
    }
    
    /**
     * 重置配置到默认值
     */
    @PostMapping("/reset")
    public ResponseEntity<Map<String, Object>> resetConfiguration() {
        log.info("重置配置到默认值");
        
        configurationService.resetToDefaults();
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "配置已重置到默认值");
        response.put("currentConfiguration", getCurrentConfiguration().getBody());
        
        return ResponseEntity.ok(response);
    }
    
    /**
     * 更新单个配置项
     */
    @PostMapping("/update/{propertyName}")
    public ResponseEntity<Map<String, Object>> updateSingleProperty(
            @PathVariable String propertyName,
            @RequestBody Map<String, Object> request) {
        
        Object value = request.get("value");
        log.info("更新单个配置项: {}={}", propertyName, value);
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            Map<String, Object> updates = Map.of(propertyName, value);
            Map<String, Boolean> results = configurationService.batchUpdateConfiguration(updates);
            
            boolean success = results.getOrDefault(propertyName, false);
            response.put("success", success);
            response.put("message", success ? "配置更新成功" : "配置更新失败");
            response.put("propertyName", propertyName);
            response.put("newValue", value);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "配置更新失败: " + e.getMessage());
            response.put("propertyName", propertyName);
            response.put("requestedValue", value);
            
            return ResponseEntity.badRequest().body(response);
        }
    }
    
    /**
     * 获取配置模式信息
     */
    @GetMapping("/modes")
    public ResponseEntity<Map<String, Object>> getConfigurationModes() {
        Map<String, Object> modes = new HashMap<>();
        
        // 嵌入模型模式
        Map<String, String> embeddingModes = new HashMap<>();
        embeddingModes.put("nomic-embed-text", "通用文本嵌入模型，适合大多数场景");
        embeddingModes.put("mxbai-embed-large", "大型嵌入模型，精度更高但速度较慢");
        embeddingModes.put("all-minilm", "轻量级嵌入模型，速度快但精度一般");
        embeddingModes.put("bge-large", "中文优化嵌入模型，适合中文文档");
        modes.put("embeddingModes", embeddingModes);
        
        // LLM模型模式
        Map<String, String> llmModes = new HashMap<>();
        llmModes.put("deepseek-r1:1.5b", "轻量级推理模型，速度快，适合简单问答");
        llmModes.put("deepseek-r1:7b", "标准推理模型，平衡性能和质量");
        llmModes.put("llama3.2:3b", "Meta开源模型，通用性强");
        llmModes.put("llama3.2:1b", "超轻量级模型，资源占用少");
        llmModes.put("qwen2.5:7b", "阿里通义千问模型，中文表现优秀");
        llmModes.put("qwen2.5:3b", "轻量级通义千问模型");
        modes.put("llmModes", llmModes);
        
        // 向量数据库模式
        Map<String, String> databaseModes = new HashMap<>();
        databaseModes.put("redis", "Redis Search，高性能，适合生产环境");
        databaseModes.put("h2-lucene", "H2+Lucene，轻量级，适合开发和测试");
        modes.put("databaseModes", databaseModes);
        
        return ResponseEntity.ok(modes);
    }
    
    /**
     * 获取配置健康状态
     */
    @GetMapping("/health")
    public ResponseEntity<ConfigurationManager.ConfigurationHealthStatus> getConfigurationHealth() {
        log.debug("获取配置健康状态");
        
        ConfigurationManager.ConfigurationHealthStatus status = configurationManager.getHealthStatus();
        
        if (status.isValid()) {
            return ResponseEntity.ok(status);
        } else {
            return ResponseEntity.status(503).body(status); // Service Unavailable
        }
    }
    
    /**
     * 强制重新加载配置
     */
    @PostMapping("/reload")
    public ResponseEntity<Map<String, Object>> reloadConfiguration() {
        log.info("强制重新加载配置");
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            configurationManager.forceReloadConfiguration();
            
            response.put("success", true);
            response.put("message", "配置重新加载成功");
            response.put("timestamp", System.currentTimeMillis());
            response.put("currentConfiguration", getCurrentConfiguration().getBody());
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "配置重新加载失败: " + e.getMessage());
            response.put("timestamp", System.currentTimeMillis());
            
            return ResponseEntity.status(500).body(response);
        }
    }
}