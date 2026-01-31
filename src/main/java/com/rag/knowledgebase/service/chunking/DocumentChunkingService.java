package com.rag.knowledgebase.service.chunking;

import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 文档切片服务
 * 
 * 管理不同的文档切片策略，提供统一的切片接口。
 * 支持可配置的切片大小、重叠策略和切片算法选择。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentChunkingService {
    
    private final RAGConfiguration ragConfiguration;
    private final FixedSizeChunkingStrategy fixedSizeStrategy;
    private final SentenceAwareChunkingStrategy sentenceAwareStrategy;
    private final ParagraphChunkingStrategy paragraphStrategy;
    
    // 策略映射
    private Map<String, ChunkingStrategy> strategies;
    
    /**
     * 初始化策略映射
     */
    private void initializeStrategies() {
        if (strategies == null) {
            strategies = new HashMap<>();
            strategies.put(fixedSizeStrategy.getStrategyName(), fixedSizeStrategy);
            strategies.put(sentenceAwareStrategy.getStrategyName(), sentenceAwareStrategy);
            strategies.put(paragraphStrategy.getStrategyName(), paragraphStrategy);
        }
    }
    
    /**
     * 使用默认配置对文档进行切片
     * 
     * @param content 文档内容
     * @param metadata 文档元数据
     * @return 文档片段列表
     */
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata) {
        return chunkDocument(content, metadata, null, null, null);
    }
    
    /**
     * 使用指定策略对文档进行切片
     * 
     * @param content 文档内容
     * @param metadata 文档元数据
     * @param strategyName 切片策略名称（可选，默认使用智能选择）
     * @return 文档片段列表
     */
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata, String strategyName) {
        return chunkDocument(content, metadata, strategyName, null, null);
    }
    
    /**
     * 使用指定参数对文档进行切片
     * 
     * @param content 文档内容
     * @param metadata 文档元数据
     * @param strategyName 切片策略名称（可选）
     * @param chunkSize 切片大小（可选）
     * @param overlap 重叠大小（可选）
     * @return 文档片段列表
     */
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata, 
                                           String strategyName, Integer chunkSize, Integer overlap) {
        if (content == null || content.trim().isEmpty()) {
            log.debug("文档内容为空，返回空切片列表");
            return List.of();
        }
        
        initializeStrategies();
        
        // 使用配置或默认值
        int actualChunkSize = chunkSize != null ? chunkSize : ragConfiguration.getChunkSize();
        int actualOverlap = overlap != null ? overlap : ragConfiguration.getChunkOverlap();
        String actualStrategy = strategyName != null ? strategyName : selectOptimalStrategy(content, metadata);
        
        log.info("开始文档切片: strategy={}, chunkSize={}, overlap={}, contentLength={}", 
                actualStrategy, actualChunkSize, actualOverlap, content.length());
        
        // 获取切片策略
        ChunkingStrategy strategy = getStrategy(actualStrategy);
        
        try {
            // 执行切片
            List<DocumentChunk> chunks = strategy.chunkDocument(content, metadata, actualChunkSize, actualOverlap);
            
            // 验证切片结果
            validateChunks(chunks, content);
            
            log.info("文档切片完成: strategy={}, chunks={}, totalChars={}", 
                    actualStrategy, chunks.size(), 
                    chunks.stream().mapToInt(c -> c.getContent().length()).sum());
            
            return chunks;
            
        } catch (Exception e) {
            log.error("文档切片失败: strategy={}, error={}", actualStrategy, e.getMessage(), e);
            throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, 
                "文档切片失败: " + e.getMessage());
        }
    }
    
    /**
     * 智能选择最优切片策略
     */
    private String selectOptimalStrategy(String content, DocumentMetadata metadata) {
        // 基于文档类型和内容特征选择策略
        String contentType = metadata.getContentType();
        
        // PDF文档通常有良好的段落结构
        if ("application/pdf".equals(contentType)) {
            // 检查是否有明显的段落分隔
            if (content.contains("\n\n") && countParagraphs(content) > 2) {
                return paragraphStrategy.getStrategyName();
            }
        }
        
        // Word文档通常有良好的句子结构
        if (contentType != null && contentType.contains("word")) {
            return sentenceAwareStrategy.getStrategyName();
        }
        
        // 检查内容特征
        int paragraphCount = countParagraphs(content);
        int sentenceCount = countSentences(content);
        
        // 如果段落数量合适，使用段落策略
        if (paragraphCount >= 3 && content.length() / paragraphCount > 200) {
            return paragraphStrategy.getStrategyName();
        }
        
        // 如果句子数量合适，使用句子感知策略
        if (sentenceCount >= 5 && content.length() / sentenceCount > 50) {
            return sentenceAwareStrategy.getStrategyName();
        }
        
        // 默认使用固定大小策略
        return fixedSizeStrategy.getStrategyName();
    }
    
    /**
     * 计算段落数量
     */
    private int countParagraphs(String content) {
        return content.split("\n\n").length;
    }
    
    /**
     * 计算句子数量
     */
    private int countSentences(String content) {
        return content.split("[.!?。！？]+").length;
    }
    
    /**
     * 获取指定的切片策略
     */
    private ChunkingStrategy getStrategy(String strategyName) {
        ChunkingStrategy strategy = strategies.get(strategyName);
        if (strategy == null) {
            log.warn("未找到切片策略: {}, 使用默认策略", strategyName);
            strategy = fixedSizeStrategy;
        }
        return strategy;
    }
    
    /**
     * 验证切片结果
     */
    private void validateChunks(List<DocumentChunk> chunks, String originalContent) {
        if (chunks.isEmpty()) {
            log.warn("切片结果为空");
            return;
        }
        
        // 验证切片内容不为空
        for (DocumentChunk chunk : chunks) {
            if (chunk.getContent() == null || chunk.getContent().trim().isEmpty()) {
                throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, "发现空的文档片段");
            }
        }
        
        // 验证切片索引连续性
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i).getChunkIndex() != i) {
                throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, 
                    "文档片段索引不连续: expected=" + i + ", actual=" + chunks.get(i).getChunkIndex());
            }
        }
        
        log.debug("切片验证通过: {} 个片段", chunks.size());
    }
    
    /**
     * 获取所有可用的切片策略
     * 
     * @return 策略名称到描述的映射
     */
    public Map<String, String> getAvailableStrategies() {
        initializeStrategies();
        Map<String, String> strategyDescriptions = new HashMap<>();
        
        for (Map.Entry<String, ChunkingStrategy> entry : strategies.entrySet()) {
            strategyDescriptions.put(entry.getKey(), entry.getValue().getDescription());
        }
        
        return strategyDescriptions;
    }
    
    /**
     * 获取当前配置的切片参数
     * 
     * @return 切片配置信息
     */
    public Map<String, Object> getChunkingConfiguration() {
        Map<String, Object> config = new HashMap<>();
        config.put("defaultChunkSize", ragConfiguration.getChunkSize());
        config.put("defaultOverlap", ragConfiguration.getChunkOverlap());
        config.put("availableStrategies", getAvailableStrategies());
        return config;
    }
    
    /**
     * 预估切片数量
     * 
     * @param contentLength 内容长度
     * @param chunkSize 切片大小
     * @param overlap 重叠大小
     * @return 预估的切片数量
     */
    public int estimateChunkCount(int contentLength, int chunkSize, int overlap) {
        if (contentLength <= 0 || chunkSize <= 0) {
            return 0;
        }
        
        if (contentLength <= chunkSize) {
            return 1;
        }
        
        // 考虑重叠的切片数量计算
        int effectiveChunkSize = chunkSize - overlap;
        if (effectiveChunkSize <= 0) {
            return 1;
        }
        
        return (int) Math.ceil((double) contentLength / effectiveChunkSize);
    }
}