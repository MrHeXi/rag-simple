package com.rag.knowledgebase.service.chunking;

import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 句子感知切片策略
 * 
 * 基于句子边界进行文档切片，确保每个片段包含完整的句子。
 * 优先保持句子完整性，同时控制片段大小在合理范围内。
 */
@Slf4j
@Component
public class SentenceAwareChunkingStrategy implements ChunkingStrategy {
    
    // 中英文句子结束标点符号
    private static final Pattern SENTENCE_PATTERN = Pattern.compile(
        "[.!?。！？]+\\s*", Pattern.MULTILINE
    );
    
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
        
        log.debug("开始句子感知切片: chunkSize={}, overlap={}, contentLength={}", 
                 chunkSize, overlap, content.length());
        
        // 将文档分割成句子
        List<Sentence> sentences = splitIntoSentences(content);
        if (sentences.isEmpty()) {
            log.warn("未能识别到任何句子，使用固定大小切片作为后备方案");
            return new FixedSizeChunkingStrategy().chunkDocument(content, metadata, chunkSize, overlap);
        }
        
        // 基于句子构建切片
        chunks = buildChunksFromSentences(sentences, metadata, chunkSize, overlap);
        
        log.info("句子感知切片完成: {} 个片段", chunks.size());
        return chunks;
    }
    
    /**
     * 将文档内容分割成句子
     */
    private List<Sentence> splitIntoSentences(String content) {
        List<Sentence> sentences = new ArrayList<>();
        Matcher matcher = SENTENCE_PATTERN.matcher(content);
        
        int lastEnd = 0;
        while (matcher.find()) {
            int start = lastEnd;
            int end = matcher.end();
            
            String sentenceText = content.substring(start, end).trim();
            if (!sentenceText.isEmpty()) {
                sentences.add(new Sentence(sentenceText, start, end));
            }
            
            lastEnd = end;
        }
        
        // 处理最后一个句子（可能没有结束标点）
        if (lastEnd < content.length()) {
            String lastSentence = content.substring(lastEnd).trim();
            if (!lastSentence.isEmpty()) {
                sentences.add(new Sentence(lastSentence, lastEnd, content.length()));
            }
        }
        
        log.debug("识别到 {} 个句子", sentences.size());
        return sentences;
    }
    
    /**
     * 基于句子构建文档切片
     */
    private List<DocumentChunk> buildChunksFromSentences(List<Sentence> sentences, DocumentMetadata metadata, 
                                                        int chunkSize, int overlap) {
        List<DocumentChunk> chunks = new ArrayList<>();
        int chunkIndex = 0;
        int sentenceIndex = 0;
        
        while (sentenceIndex < sentences.size()) {
            StringBuilder chunkContent = new StringBuilder();
            int chunkStart = sentences.get(sentenceIndex).start;
            int chunkEnd = chunkStart;
            int currentSentenceIndex = sentenceIndex;
            
            // 添加句子直到达到chunk大小限制
            while (currentSentenceIndex < sentences.size()) {
                Sentence sentence = sentences.get(currentSentenceIndex);
                
                // 检查添加这个句子是否会超过大小限制
                if (chunkContent.length() > 0 && 
                    chunkContent.length() + sentence.text.length() > chunkSize) {
                    break;
                }
                
                if (chunkContent.length() > 0) {
                    chunkContent.append(" ");
                }
                chunkContent.append(sentence.text);
                chunkEnd = sentence.end;
                currentSentenceIndex++;
            }
            
            // 创建切片
            if (chunkContent.length() > 0) {
                DocumentChunk chunk = createChunk(
                    chunkContent.toString().trim(), 
                    metadata, 
                    chunkIndex, 
                    chunkStart, 
                    chunkEnd
                );
                chunks.add(chunk);
                chunkIndex++;
            }
            
            // 计算下一个切片的起始位置（考虑重叠）
            sentenceIndex = calculateNextStartIndex(sentences, sentenceIndex, currentSentenceIndex, overlap);
        }
        
        return chunks;
    }
    
    /**
     * 计算下一个切片的起始句子索引（考虑重叠）
     */
    private int calculateNextStartIndex(List<Sentence> sentences, int currentStart, int currentEnd, int overlap) {
        if (overlap <= 0 || currentEnd >= sentences.size()) {
            return currentEnd;
        }
        
        // 计算重叠的字符数
        int overlapChars = 0;
        int backtrackIndex = currentEnd - 1;
        
        while (backtrackIndex >= currentStart && overlapChars < overlap) {
            overlapChars += sentences.get(backtrackIndex).text.length();
            if (overlapChars < overlap) {
                backtrackIndex--;
            }
        }
        
        return Math.max(currentStart + 1, backtrackIndex);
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
        chunkMetadata.put("sentenceCount", countSentences(content));
        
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
     * 计算内容中的句子数量
     */
    private int countSentences(String content) {
        Matcher matcher = SENTENCE_PATTERN.matcher(content);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return Math.max(count, 1); // 至少有一个句子
    }
    
    /**
     * 计算片段重要性评分
     */
    private double calculateImportance(String content) {
        double importance = 0.0;
        
        // 基础分数：基于句子完整性
        importance += 0.4;
        
        // 内容长度加分
        importance += Math.min(content.length() / 1000.0, 1.0) * 0.2;
        
        // 关键词加分
        String lowerContent = content.toLowerCase();
        String[] keywords = {"重要", "关键", "核心", "主要", "总结", "结论", "摘要", "因此", "所以"};
        for (String keyword : keywords) {
            if (lowerContent.contains(keyword)) {
                importance += 0.05;
            }
        }
        
        // 句子数量加分（更多句子通常意味着更完整的信息）
        int sentenceCount = countSentences(content);
        importance += Math.min(sentenceCount / 10.0, 0.2);
        
        return Math.min(importance, 1.0);
    }
    
    @Override
    public String getStrategyName() {
        return "sentence-aware";
    }
    
    @Override
    public String getDescription() {
        return "句子感知切片策略，基于句子边界进行切分，确保每个片段包含完整句子";
    }
    
    /**
     * 句子数据结构
     */
    private static class Sentence {
        final String text;
        final int start;
        final int end;
        
        Sentence(String text, int start, int end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }
    }
}