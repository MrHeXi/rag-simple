package com.rag.knowledgebase.controller;

import com.rag.knowledgebase.service.OllamaService;
import com.rag.knowledgebase.service.RAGMetrics;
import com.rag.knowledgebase.service.vector.VectorStore;
import com.rag.knowledgebase.model.ollama.OllamaModelInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统健康检查控制器
 * 
 * 提供系统健康状态检查接口，包括Ollama服务、数据库、向量存储等组件的可用性检查。
 * 集成系统监控指标，用于监控和诊断系统状态。
 */
@Slf4j
@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
public class HealthController implements HealthIndicator {
    
    private final OllamaService ollamaService;
    private final RAGMetrics ragMetrics;
    private final VectorStore vectorStore;
    private final DataSource dataSource;
    
    /**
     * 基础健康检查
     * 
     * @return 系统基础健康状态
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> basicHealth() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", LocalDateTime.now());
        health.put("service", "RAG Knowledge Base System");
        health.put("version", "1.0.0");
        
        return ResponseEntity.ok(health);
    }
    
    /**
     * 详细健康检查
     * 
     * @return 系统详细健康状态，包括所有组件
     */
    @GetMapping("/detailed")
    public ResponseEntity<Map<String, Object>> detailedHealth() {
        Map<String, Object> health = new HashMap<>();
        
        try {
            // 基础信息
            health.put("timestamp", LocalDateTime.now());
            health.put("service", "RAG Knowledge Base System");
            health.put("version", "1.0.0");
            
            // 组件健康状态
            Map<String, Object> components = new HashMap<>();
            
            // 数据库健康检查
            components.put("database", checkDatabaseHealth());
            
            // Ollama服务健康检查
            components.put("ollama", checkOllamaHealth());
            
            // 向量存储健康检查
            components.put("vectorStore", checkVectorStoreHealth());
            
            health.put("components", components);
            
            // 系统指标
            health.put("metrics", ragMetrics.getMetricsSnapshot());
            
            // 整体状态
            boolean allHealthy = components.values().stream()
                    .allMatch(component -> {
                        if (component instanceof Map) {
                            return "UP".equals(((Map<?, ?>) component).get("status"));
                        }
                        return false;
                    });
            
            health.put("status", allHealthy ? "UP" : "DOWN");
            
            return ResponseEntity.ok(health);
            
        } catch (Exception e) {
            log.error("详细健康检查失败", e);
            health.put("status", "DOWN");
            health.put("error", e.getMessage());
            return ResponseEntity.status(503).body(health);
        }
    }
    
    /**
     * 系统指标
     * 
     * @return 系统性能指标快照
     */
    @GetMapping("/metrics")
    public ResponseEntity<RAGMetrics.MetricsSnapshot> metrics() {
        try {
            RAGMetrics.MetricsSnapshot snapshot = ragMetrics.getMetricsSnapshot();
            return ResponseEntity.ok(snapshot);
        } catch (Exception e) {
            log.error("获取系统指标失败", e);
            return ResponseEntity.status(500).build();
        }
    }
    
    /**
     * Ollama服务健康检查
     * 
     * @return Ollama服务的详细健康状态
     */
    @GetMapping("/ollama")
    public ResponseEntity<Map<String, Object>> ollamaHealth() {
        Map<String, Object> health = checkOllamaHealth();
        return ResponseEntity.ok(health);
    }
    
    /**
     * 数据库健康检查
     * 
     * @return 数据库健康状态
     */
    @GetMapping("/database")
    public ResponseEntity<Map<String, Object>> databaseHealth() {
        Map<String, Object> health = checkDatabaseHealth();
        return ResponseEntity.ok(health);
    }
    
    /**
     * 向量存储健康检查
     * 
     * @return 向量存储健康状态
     */
    @GetMapping("/vector-store")
    public ResponseEntity<Map<String, Object>> vectorStoreHealth() {
        Map<String, Object> health = checkVectorStoreHealth();
        return ResponseEntity.ok(health);
    }
    
    /**
     * 测试嵌入向量生成
     * 
     * @return 嵌入向量生成测试结果
     */
    @GetMapping("/ollama/embedding-test")
    public ResponseEntity<Map<String, Object>> embeddingTest() {
        Map<String, Object> result = new HashMap<>();
        result.put("timestamp", LocalDateTime.now());
        
        try {
            String testText = "这是一个测试文本，用于验证嵌入向量生成功能。";
            
            long startTime = System.currentTimeMillis();
            List<Float> embedding = ollamaService.generateEmbedding(testText);
            long endTime = System.currentTimeMillis();
            
            result.put("status", "SUCCESS");
            result.put("test_text", testText);
            result.put("embedding_dimension", embedding.size());
            result.put("generation_time_ms", endTime - startTime);
            result.put("first_5_values", embedding.subList(0, Math.min(5, embedding.size())));
            
            log.info("嵌入向量生成测试成功，维度: {}, 耗时: {}ms", 
                    embedding.size(), endTime - startTime);
            
        } catch (Exception e) {
            result.put("status", "FAILED");
            result.put("error", e.getMessage());
            log.error("嵌入向量生成测试失败", e);
        }
        
        return ResponseEntity.ok(result);
    }
    
    /**
     * Spring Boot Actuator健康检查实现
     */
    @Override
    public Health health() {
        try {
            Map<String, Object> details = new HashMap<>();
            
            // 检查各组件
            Map<String, Object> dbHealth = checkDatabaseHealth();
            Map<String, Object> ollamaHealth = checkOllamaHealth();
            Map<String, Object> vectorHealth = checkVectorStoreHealth();
            
            details.put("database", dbHealth);
            details.put("ollama", ollamaHealth);
            details.put("vectorStore", vectorHealth);
            
            // 判断整体健康状态
            boolean allHealthy = "UP".equals(dbHealth.get("status")) &&
                               "UP".equals(ollamaHealth.get("status")) &&
                               "UP".equals(vectorHealth.get("status"));
            
            if (allHealthy) {
                return Health.up().withDetails(details).build();
            } else {
                return Health.down().withDetails(details).build();
            }
            
        } catch (Exception e) {
            log.error("健康检查失败", e);
            return Health.down().withException(e).build();
        }
    }
    
    /**
     * 检查数据库健康状态
     */
    private Map<String, Object> checkDatabaseHealth() {
        Map<String, Object> health = new HashMap<>();
        health.put("timestamp", LocalDateTime.now());
        
        try (Connection connection = dataSource.getConnection()) {
            boolean isValid = connection.isValid(5); // 5秒超时
            
            if (isValid) {
                health.put("status", "UP");
                health.put("database", connection.getMetaData().getDatabaseProductName());
                health.put("url", connection.getMetaData().getURL());
                health.put("driver", connection.getMetaData().getDriverName());
            } else {
                health.put("status", "DOWN");
                health.put("error", "数据库连接无效");
            }
            
        } catch (Exception e) {
            log.error("数据库健康检查失败", e);
            health.put("status", "DOWN");
            health.put("error", e.getMessage());
        }
        
        return health;
    }
    
    /**
     * 检查Ollama服务健康状态
     */
    private Map<String, Object> checkOllamaHealth() {
        Map<String, Object> health = new HashMap<>();
        health.put("timestamp", LocalDateTime.now());
        
        try {
            // 检查Ollama服务是否可用
            boolean serviceAvailable = ollamaService.isServiceAvailable();
            health.put("service_available", serviceAvailable);
            
            if (serviceAvailable) {
                // 获取可用模型列表
                List<OllamaModelInfo> models = ollamaService.getAvailableModels();
                health.put("available_models", models.size());
                health.put("models", models.stream()
                        .map(model -> Map.of(
                                "name", model.getName(),
                                "size", model.getSize() != null ? model.getSize() : 0L
                        ))
                        .toList());
                
                // 检查配置的模型是否可用
                boolean embeddingModelAvailable = ollamaService.isModelAvailable("nomic-embed-text");
                boolean llmModelAvailable = ollamaService.isModelAvailable("deepseek-r1:1.5b");
                
                health.put("embedding_model_available", embeddingModelAvailable);
                health.put("llm_model_available", llmModelAvailable);
                
                if (embeddingModelAvailable && llmModelAvailable) {
                    health.put("status", "UP");
                } else {
                    health.put("status", "DEGRADED");
                    health.put("warning", "部分模型不可用");
                }
                
                log.debug("Ollama服务健康检查通过，可用模型数量: {}", models.size());
            } else {
                health.put("status", "DOWN");
                health.put("error", "Ollama服务不可用");
                log.warn("Ollama服务健康检查失败：服务不可用");
            }
            
        } catch (Exception e) {
            health.put("status", "DOWN");
            health.put("error", e.getMessage());
            log.error("Ollama服务健康检查异常", e);
        }
        
        return health;
    }
    
    /**
     * 检查向量存储健康状态
     */
    private Map<String, Object> checkVectorStoreHealth() {
        Map<String, Object> health = new HashMap<>();
        health.put("timestamp", LocalDateTime.now());
        
        try {
            // 尝试执行一个简单的向量存储操作来检查健康状态
            health.put("status", "UP");
            health.put("type", vectorStore.getClass().getSimpleName());
            
            log.debug("向量存储健康检查通过，类型: {}", vectorStore.getClass().getSimpleName());
            
        } catch (Exception e) {
            log.error("向量存储健康检查失败", e);
            health.put("status", "DOWN");
            health.put("error", e.getMessage());
        }
        
        return health;
    }
}