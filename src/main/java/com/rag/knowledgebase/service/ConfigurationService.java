package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 配置管理服务
 * 
 * 负责RAG系统的动态配置管理，包括模型切换、配置验证、
 * 配置变更监听和配置状态管理等功能。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigurationService {
    
    private final RAGConfiguration ragConfiguration;
    private final OllamaService ollamaService;
    private final Validator validator;
    
    // 配置变更历史记录
    private final Map<String, List<ConfigurationChange>> changeHistory = new ConcurrentHashMap<>();
    
    // 配置验证缓存
    private final Map<String, Boolean> validationCache = new ConcurrentHashMap<>();
    
    /**
     * 切换嵌入模型
     * 
     * @param modelName 新的嵌入模型名称
     * @return 切换是否成功
     */
    public boolean switchEmbeddingModel(String modelName) {
        log.info("尝试切换嵌入模型: {}", modelName);
        
        try {
            // 1. 验证模型名称
            if (!ragConfiguration.isEmbeddingModelSupported(modelName)) {
                throw new RAGException(ErrorCode.INVALID_CONFIGURATION, 
                    "不支持的嵌入模型: " + modelName);
            }
            
            // 2. 检查模型可用性
            if (!isModelAvailable(modelName)) {
                throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    "嵌入模型不可用: " + modelName);
            }
            
            // 3. 更新配置
            String oldModel = ragConfiguration.getEmbeddingModel();
            ragConfiguration.updateEmbeddingModel(modelName);
            
            // 4. 记录变更
            recordConfigurationChange("embeddingModel", oldModel, modelName);
            
            // 5. 清除相关缓存
            clearValidationCache("embeddingModel");
            
            log.info("嵌入模型切换成功: {} -> {}", oldModel, modelName);
            return true;
            
        } catch (Exception e) {
            log.error("嵌入模型切换失败: {}", e.getMessage(), e);
            throw new RAGException(ErrorCode.INVALID_CONFIGURATION, 
                "嵌入模型切换失败: " + e.getMessage());
        }
    }
    
    /**
     * 切换LLM模型
     * 
     * @param modelName 新的LLM模型名称
     * @return 切换是否成功
     */
    public boolean switchLlmModel(String modelName) {
        log.info("尝试切换LLM模型: {}", modelName);
        
        try {
            // 1. 验证模型名称
            if (!ragConfiguration.isLlmModelSupported(modelName)) {
                throw new RAGException(ErrorCode.INVALID_CONFIGURATION, 
                    "不支持的LLM模型: " + modelName);
            }
            
            // 2. 检查模型可用性
            if (!isModelAvailable(modelName)) {
                throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    "LLM模型不可用: " + modelName);
            }
            
            // 3. 更新配置
            String oldModel = ragConfiguration.getLlmModel();
            ragConfiguration.updateLlmModel(modelName);
            
            // 4. 记录变更
            recordConfigurationChange("llmModel", oldModel, modelName);
            
            // 5. 清除相关缓存
            clearValidationCache("llmModel");
            
            log.info("LLM模型切换成功: {} -> {}", oldModel, modelName);
            return true;
            
        } catch (Exception e) {
            log.error("LLM模型切换失败: {}", e.getMessage(), e);
            throw new RAGException(ErrorCode.INVALID_CONFIGURATION, 
                "LLM模型切换失败: " + e.getMessage());
        }
    }
    
    /**
     * 切换向量数据库
     * 
     * @param databaseType 新的向量数据库类型
     * @return 切换是否成功
     */
    public boolean switchVectorDatabase(String databaseType) {
        log.info("尝试切换向量数据库: {}", databaseType);
        
        try {
            // 1. 验证数据库类型
            if (!ragConfiguration.isVectorDatabaseSupported(databaseType)) {
                throw new RAGException(ErrorCode.INVALID_CONFIGURATION, 
                    "不支持的向量数据库类型: " + databaseType);
            }
            
            // 2. 检查数据库可用性
            if (!isDatabaseAvailable(databaseType)) {
                throw new RAGException(ErrorCode.STORAGE_ERROR, 
                    "向量数据库不可用: " + databaseType);
            }
            
            // 3. 更新配置
            String oldDatabase = ragConfiguration.getVectorDatabase();
            ragConfiguration.updateVectorDatabase(databaseType);
            
            // 4. 记录变更
            recordConfigurationChange("vectorDatabase", oldDatabase, databaseType);
            
            // 5. 清除相关缓存
            clearValidationCache("vectorDatabase");
            
            log.info("向量数据库切换成功: {} -> {}", oldDatabase, databaseType);
            return true;
            
        } catch (Exception e) {
            log.error("向量数据库切换失败: {}", e.getMessage(), e);
            throw new RAGException(ErrorCode.STORAGE_ERROR, 
                "向量数据库切换失败: " + e.getMessage());
        }
    }
    
    /**
     * 批量更新配置
     * 
     * @param configUpdates 配置更新映射
     * @return 更新结果
     */
    public Map<String, Boolean> batchUpdateConfiguration(Map<String, Object> configUpdates) {
        log.info("批量更新配置: {}", configUpdates);
        
        Map<String, Boolean> results = new HashMap<>();
        
        for (Map.Entry<String, Object> entry : configUpdates.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            
            try {
                boolean success = updateSingleConfiguration(key, value);
                results.put(key, success);
            } catch (Exception e) {
                log.error("配置更新失败 [{}={}]: {}", key, value, e.getMessage());
                results.put(key, false);
            }
        }
        
        return results;
    }
    
    /**
     * 验证配置的完整性
     * 
     * @return 验证结果
     */
    public ConfigurationValidationResult validateConfiguration() {
        log.debug("开始验证RAG配置");
        
        Set<ConstraintViolation<RAGConfiguration>> violations = validator.validate(ragConfiguration);
        
        ConfigurationValidationResult result = new ConfigurationValidationResult();
        result.setValid(violations.isEmpty() && ragConfiguration.isValid());
        
        if (!violations.isEmpty()) {
            List<String> errors = new ArrayList<>();
            for (ConstraintViolation<RAGConfiguration> violation : violations) {
                errors.add(violation.getPropertyPath() + ": " + violation.getMessage());
            }
            result.setErrors(errors);
        }
        
        // 检查模型可用性
        List<String> warnings = new ArrayList<>();
        if (!isModelAvailable(ragConfiguration.getEmbeddingModel())) {
            warnings.add("嵌入模型不可用: " + ragConfiguration.getEmbeddingModel());
        }
        if (!isModelAvailable(ragConfiguration.getLlmModel())) {
            warnings.add("LLM模型不可用: " + ragConfiguration.getLlmModel());
        }
        if (!isDatabaseAvailable(ragConfiguration.getVectorDatabase())) {
            warnings.add("向量数据库不可用: " + ragConfiguration.getVectorDatabase());
        }
        
        result.setWarnings(warnings);
        
        log.debug("配置验证完成: valid={}, errors={}, warnings={}", 
                result.isValid(), result.getErrors().size(), result.getWarnings().size());
        
        return result;
    }
    
    /**
     * 获取支持的模型列表
     * 
     * @return 支持的模型信息
     */
    public SupportedModelsInfo getSupportedModels() {
        SupportedModelsInfo info = new SupportedModelsInfo();
        info.setEmbeddingModels(ragConfiguration.getSupportedEmbeddingModels());
        info.setLlmModels(ragConfiguration.getSupportedLlmModels());
        info.setVectorDatabases(Arrays.asList("redis", "h2-lucene"));
        
        // 检查模型可用性
        Map<String, Boolean> embeddingAvailability = new HashMap<>();
        for (String model : ragConfiguration.getSupportedEmbeddingModels()) {
            embeddingAvailability.put(model, isModelAvailable(model));
        }
        info.setEmbeddingModelAvailability(embeddingAvailability);
        
        Map<String, Boolean> llmAvailability = new HashMap<>();
        for (String model : ragConfiguration.getSupportedLlmModels()) {
            llmAvailability.put(model, isModelAvailable(model));
        }
        info.setLlmModelAvailability(llmAvailability);
        
        return info;
    }
    
    /**
     * 获取配置变更历史
     * 
     * @param propertyName 属性名称，null表示获取所有变更
     * @return 变更历史列表
     */
    public List<ConfigurationChange> getChangeHistory(String propertyName) {
        if (propertyName == null) {
            return changeHistory.values().stream()
                    .flatMap(List::stream)
                    .sorted(Comparator.comparing(ConfigurationChange::getTimestamp).reversed())
                    .toList();
        }
        
        return changeHistory.getOrDefault(propertyName, Collections.emptyList());
    }
    
    /**
     * 重置配置到默认值
     */
    public void resetToDefaults() {
        log.info("重置配置到默认值");
        
        ragConfiguration.setEmbeddingModel("nomic-embed-text");
        ragConfiguration.setLlmModel("deepseek-r1:1.5b");
        ragConfiguration.setVectorDatabase("redis");
        ragConfiguration.setChunkSize(1000);
        ragConfiguration.setChunkOverlap(200);
        ragConfiguration.setMaxRetrievalResults(5);
        ragConfiguration.setSimilarityThreshold(0.7);
        ragConfiguration.setMaxTokens(2000);
        ragConfiguration.setTemperature(0.1);
        
        // 清除缓存和历史
        validationCache.clear();
        changeHistory.clear();
        
        log.info("配置已重置到默认值");
    }
    
    /**
     * 监听配置变更事件
     */
    @EventListener
    public void handleConfigurationChange(RAGConfiguration.ConfigurationChangeEvent event) {
        log.info("处理配置变更事件: {}", event);
        
        // 这里可以添加配置变更后的处理逻辑
        // 例如：重新初始化相关服务、清除缓存等
        
        switch (event.getPropertyName()) {
            case "embeddingModel":
                handleEmbeddingModelChange((String) event.getOldValue(), (String) event.getNewValue());
                break;
            case "llmModel":
                handleLlmModelChange((String) event.getOldValue(), (String) event.getNewValue());
                break;
            case "vectorDatabase":
                handleVectorDatabaseChange((String) event.getOldValue(), (String) event.getNewValue());
                break;
        }
    }
    
    // 私有辅助方法
    
    private boolean updateSingleConfiguration(String key, Object value) {
        switch (key) {
            case "embeddingModel":
                return switchEmbeddingModel((String) value);
            case "llmModel":
                return switchLlmModel((String) value);
            case "vectorDatabase":
                return switchVectorDatabase((String) value);
            case "chunkSize":
                ragConfiguration.setChunkSize((Integer) value);
                return true;
            case "chunkOverlap":
                ragConfiguration.setChunkOverlap((Integer) value);
                return true;
            case "maxRetrievalResults":
                ragConfiguration.setMaxRetrievalResults((Integer) value);
                return true;
            case "similarityThreshold":
                ragConfiguration.setSimilarityThreshold((Double) value);
                return true;
            case "maxTokens":
                ragConfiguration.setMaxTokens((Integer) value);
                return true;
            case "temperature":
                ragConfiguration.setTemperature((Double) value);
                return true;
            default:
                throw new RAGException(ErrorCode.INVALID_CONFIGURATION, 
                    "不支持的配置项: " + key);
        }
    }
    
    private boolean isModelAvailable(String modelName) {
        String cacheKey = "model_" + modelName;
        return validationCache.computeIfAbsent(cacheKey, k -> {
            try {
                return ollamaService.isModelAvailable(modelName);
            } catch (Exception e) {
                log.warn("检查模型可用性失败 [{}]: {}", modelName, e.getMessage());
                return false;
            }
        });
    }
    
    private boolean isDatabaseAvailable(String databaseType) {
        String cacheKey = "database_" + databaseType;
        return validationCache.computeIfAbsent(cacheKey, k -> {
            // 这里可以添加数据库连接检查逻辑
            // 暂时返回true，实际实现中应该检查Redis或H2的连接状态
            return true;
        });
    }
    
    private void recordConfigurationChange(String propertyName, Object oldValue, Object newValue) {
        ConfigurationChange change = new ConfigurationChange(propertyName, oldValue, newValue);
        changeHistory.computeIfAbsent(propertyName, k -> new ArrayList<>()).add(change);
        
        // 限制历史记录数量
        List<ConfigurationChange> history = changeHistory.get(propertyName);
        if (history.size() > 100) {
            history.remove(0);
        }
    }
    
    private void clearValidationCache(String prefix) {
        validationCache.entrySet().removeIf(entry -> entry.getKey().startsWith(prefix));
    }
    
    private void handleEmbeddingModelChange(String oldModel, String newModel) {
        log.info("处理嵌入模型变更: {} -> {}", oldModel, newModel);
        // 这里可以添加嵌入模型变更后的处理逻辑
        // 例如：重新初始化向量化服务
    }
    
    private void handleLlmModelChange(String oldModel, String newModel) {
        log.info("处理LLM模型变更: {} -> {}", oldModel, newModel);
        // 这里可以添加LLM模型变更后的处理逻辑
        // 例如：重新初始化问答服务
    }
    
    private void handleVectorDatabaseChange(String oldDatabase, String newDatabase) {
        log.info("处理向量数据库变更: {} -> {}", oldDatabase, newDatabase);
        // 这里可以添加向量数据库变更后的处理逻辑
        // 例如：重新初始化向量存储服务
    }
    
    // 内部数据类
    
    public static class ConfigurationValidationResult {
        private boolean valid;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();
        
        // Getters and Setters
        public boolean isValid() { return valid; }
        public void setValid(boolean valid) { this.valid = valid; }
        public List<String> getErrors() { return errors; }
        public void setErrors(List<String> errors) { this.errors = errors; }
        public List<String> getWarnings() { return warnings; }
        public void setWarnings(List<String> warnings) { this.warnings = warnings; }
    }
    
    public static class SupportedModelsInfo {
        private List<String> embeddingModels;
        private List<String> llmModels;
        private List<String> vectorDatabases;
        private Map<String, Boolean> embeddingModelAvailability;
        private Map<String, Boolean> llmModelAvailability;
        
        // Getters and Setters
        public List<String> getEmbeddingModels() { return embeddingModels; }
        public void setEmbeddingModels(List<String> embeddingModels) { this.embeddingModels = embeddingModels; }
        public List<String> getLlmModels() { return llmModels; }
        public void setLlmModels(List<String> llmModels) { this.llmModels = llmModels; }
        public List<String> getVectorDatabases() { return vectorDatabases; }
        public void setVectorDatabases(List<String> vectorDatabases) { this.vectorDatabases = vectorDatabases; }
        public Map<String, Boolean> getEmbeddingModelAvailability() { return embeddingModelAvailability; }
        public void setEmbeddingModelAvailability(Map<String, Boolean> embeddingModelAvailability) { this.embeddingModelAvailability = embeddingModelAvailability; }
        public Map<String, Boolean> getLlmModelAvailability() { return llmModelAvailability; }
        public void setLlmModelAvailability(Map<String, Boolean> llmModelAvailability) { this.llmModelAvailability = llmModelAvailability; }
    }
    
    public static class ConfigurationChange {
        private final String propertyName;
        private final Object oldValue;
        private final Object newValue;
        private final long timestamp;
        
        public ConfigurationChange(String propertyName, Object oldValue, Object newValue) {
            this.propertyName = propertyName;
            this.oldValue = oldValue;
            this.newValue = newValue;
            this.timestamp = System.currentTimeMillis();
        }
        
        // Getters
        public String getPropertyName() { return propertyName; }
        public Object getOldValue() { return oldValue; }
        public Object getNewValue() { return newValue; }
        public long getTimestamp() { return timestamp; }
    }
}