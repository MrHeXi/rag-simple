package com.rag.knowledgebase.service.chunking;

import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 固定大小切片策略
 * 
 * 按照固定的字符数量对文档进行切片，支持重叠策略。
 * 在切片边界处尝试在句号、换行符或空格处切分，避免切断单词或句子。
 */
@Slf4j
@Component
public class FixedSizeChunkingStrategy implements ChunkingStrategy {
    
    @Override
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata, int chunkSize, int overlap) {
        List<DocumentChunk> chunks = new ArrayList<>();
        
        if (content == null || content.trim().isEmpty()) {
            log.debug("文档内容为空，返回空切片列表");
            return chunks;
        }
        
        if (!validateParameters(chunkSize, overlap)) {
            throw new IllegalArgumentException("无效的切片参数: chunkSize=" + chunkSize + ", overlap=" + overlap);
        }
        
        log.debug("开始固定大小切片: chunkSize={}, overlap={}, contentLength={}", 
                 chunkSize, overlap, content.length());
        
        int start = 0;
        int chunkIndex = 0;
        
        while (start < content.length()) {
            int end = Math.min(start + chunkSize, content.length());
            
            // 尝试在合适的位置切分，避免切断单词或句子
            if (end < content.length()) {
                end = findOptimalCutPoint(content, start, end, chunkSize);
            }
            
            String chunkContent = content.substring(start, end).trim();
            
            if (!chunkContent.isEmpty()) {
                DocumentChunk chunk = createChunk(chunkContent, metadata, chunkIndex, start, end);
                chunks.add(chunk);
                chunkIndex++;
            }
            
            // 计算下一个切片的起始位置（考虑重叠）
            start = Math.max(start + 1, end - overlap);
        }
        
        log.info("固定大小切片完成: {} 个片段", chunks.size());
        return chunks;
    }
    
    /**
     * 寻找最佳切分点，避免切断单词或句子
     */
    private int findOptimalCutPoint(String content, int start, int end, int chunkSize) {
        // 优先级：句号 > 换行符 > 空格
        int lastPeriod = content.lastIndexOf('.', end);
        int lastNewline = content.lastIndexOf('\n', end);
        int lastSpace = content.lastIndexOf(' ', end);
        
        // 确保切分点不会太靠前（至少保留一半的chunk大小）
        int minCutPoint = start + chunkSize / 2;
        
        // 优先选择句号作为切分点
        if (lastPeriod > minCutPoint) {
            return lastPeriod + 1;
        }
        
        // 其次选择换行符
        if (lastNewline > minCutPoint) {
            return lastNewline + 1;
        }
        
        // 最后选择空格
        if (lastSpace > minCutPoint) {
            return lastSpace + 1;
        }
        
        // 如果都不合适，就在原位置切分
        return end;
    }
    
    /**
     * 创建文档片段对象
     */
    private DocumentChunk createChunk(String content, DocumentMetadata metadata, 
                                    int chunkIndex, int startPosition, int endPosition) {
        Map<String, Object> chunkMetadata = new HashMap<>();
        chunkMetadata.put("documentTitle", metadata.getTitle());
        chunkMetadata.put("documentFilename", metadata.getFilename());
        chunkMetadata.put("chunkSize", content.length());
        chunkMetadata.put("strategy", getStrategyName());
        chunkMetadata.put("contentType", metadata.getContentType());
        
        return DocumentChunk.builder()
                .id(UUID.randomUUID().toString())
                .documentId(metadata.getId())
                .content(content)
                .chunkIndex(chunkIndex)
                .startPosition(startPosition)
                .endPosition(endPosition)
                .metadata(chunkMetadata)
                .type("text")
                .importance(calculateImportance(content))
                .build();
    }
    
    /**
     * 计算片段重要性评分
     * 基于内容长度、关键词密度等因素
     */
    private double calculateImportance(String content) {
        double importance = 0.0;
        
        // 基础分数：基于内容长度
        importance += Math.min(content.length() / 1000.0, 1.0) * 0.3;
        
        // 关键词加分
        String lowerContent = content.toLowerCase();
        String[] keywords = {"重要", "关键", "核心", "主要", "总结", "结论", "摘要"};
        for (String keyword : keywords) {
            if (lowerContent.contains(keyword)) {
                importance += 0.1;
            }
        }
        
        // 句子完整性加分
        if (content.trim().endsWith(".") || content.trim().endsWith("。")) {
            importance += 0.1;
        }
        
        return Math.min(importance, 1.0);
    }
    
    @Override
    public String getStrategyName() {
        return "fixed-size";
    }
    
    @Override
    public String getDescription() {
        return "固定大小切片策略，按照指定字符数量切分文档，支持重叠和智能边界检测";
    }
}