package com.rag.knowledgebase.controller;

import com.rag.knowledgebase.service.OllamaService;
import com.rag.knowledgebase.model.ollama.OllamaModelInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 健康检查控制器
 * 
 * 提供系统健康状态检查接口，包括Ollama服务的可用性检查。
 * 用于监控和诊断系统状态。
 */
@Slf4j
@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
public class HealthController {
    
    private final OllamaService ollamaService;
    
    /**
     * 基础健康检查
     * 
     * @return 系统基础健康状态
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", System.currentTimeMillis());
        health.put("service", "RAG Knowledge Base System");
        
        return ResponseEntity.ok(health);
    }
    
    /**
     * Ollama服务健康检查
     * 
     * @return Ollama服务的详细健康状态
     */
    @GetMapping("/ollama")
    public ResponseEntity<Map<String, Object>> ollamaHealth() {
        Map<String, Object> health = new HashMap<>();
        health.put("timestamp", System.currentTimeMillis());
        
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
                health.put("embedding_model_available", 
                        ollamaService.isModelAvailable("nomic-embed-text"));
                health.put("llm_model_available", 
                        ollamaService.isModelAvailable("deepseek-r1:1.5b"));
                
                health.put("status", "UP");
                log.info("Ollama服务健康检查通过，可用模型数量: {}", models.size());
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
        result.put("timestamp", System.currentTimeMillis());
        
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
}