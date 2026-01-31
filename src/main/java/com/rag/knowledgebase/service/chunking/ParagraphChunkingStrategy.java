package com.rag.knowledgebase.service.chunking;

import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 段落切片策略
 * 
 * 基于段落边界进行文档切片，保持段落的完整性。
 * 适用于结构化文档，如学术论文、技术文档等。
 */
@Slf4j
@Component
public class ParagraphChunkingStrategy implements ChunkingStrategy {
    
    // 段落分隔符：双换行符或多个换行符
    private static final String PARAGRAPH_SEPARATOR = "\n\n";
    private static final String MULTIPLE_NEWLINES = "\n{2,}";
    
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
        
        log.debug("开始段落切片: chunkSize={}, overlap={}, contentLength={}", 
                 chunkSize, overlap, content.length());
        
        // 将文档分割成段落
        List<Paragraph> paragraphs = splitIntoParagraphs(content);
        if (paragraphs.isEmpty()) {
            log.warn("未能识别到任何段落，使用句子感知切片作为后备方案");
            return new SentenceAwareChunkingStrategy().chunkDocument(content, metadata, chunkSize, overlap);
        }
        
        // 基于段落构建切片
        chunks = buildChunksFromParagraphs(paragraphs, metadata, chunkSize, overlap);
        
        log.info("段落切片完成: {} 个片段", chunks.size());
        return chunks;
    }
    
    /**
     * 将文档内容分割成段落
     */
    private List<Paragraph> splitIntoParagraphs(String content) {
        List<Paragraph> paragraphs = new ArrayList<>();
        
        // 标准化换行符
        String normalizedContent = content.replaceAll("\r\n", "\n").replaceAll("\r", "\n");
        
        // 按段落分割
        String[] paragraphTexts = normalizedContent.split(MULTIPLE_NEWLINES);
        
        int currentPosition = 0;
        for (String paragraphText : paragraphTexts) {
            String trimmedText = paragraphText.trim();
            if (!trimmedText.isEmpty()) {
                int start = normalizedContent.indexOf(paragraphText, currentPosition);
                int end = start + paragraphText.length();
                
                paragraphs.add(new Paragraph(trimmedText, start, end));
                currentPosition = end;
            }
        }
        
        log.debug("识别到 {} 个段落", paragraphs.size());
        return paragraphs;
    }
    
    /**
     * 基于段落构建文档切片
     */
    private List<DocumentChunk> buildChunksFromParagraphs(List<Paragraph> paragraphs, DocumentMetadata metadata, 
                                                         int chunkSize, int overlap) {
        List<DocumentChunk> chunks = new ArrayList<>();
        int chunkIndex = 0;
        int paragraphIndex = 0;
        
        while (paragraphIndex < paragraphs.size()) {
            StringBuilder chunkContent = new StringBuilder();
            int chunkStart = paragraphs.get(paragraphIndex).start;
            int chunkEnd = chunkStart;
            int currentParagraphIndex = paragraphIndex;
            List<String> paragraphTitles = new ArrayList<>();
            
            // 添加段落直到达到chunk大小限制
            while (currentParagraphIndex < paragraphs.size()) {
                Paragraph paragraph = paragraphs.get(currentParagraphIndex);
                
                // 检查添加这个段落是否会超过大小限制
                if (chunkContent.length() > 0 && 
                    chunkContent.length() + paragraph.text.length() > chunkSize) {
                    break;
                }
                
                if (chunkContent.length() > 0) {
                    chunkContent.append("\n\n");
                }
                chunkContent.append(paragraph.text);
                chunkEnd = paragraph.end;
                
                // 尝试提取段落标题
                String title = extractParagraphTitle(paragraph.text);
                if (title != null) {
                    paragraphTitles.add(title);
                }
                
                currentParagraphIndex++;
            }
            
            // 创建切片
            if (chunkContent.length() > 0) {
                DocumentChunk chunk = createChunk(
                    chunkContent.toString().trim(), 
                    metadata, 
                    chunkIndex, 
                    chunkStart, 
                    chunkEnd,
                    paragraphTitles
                );
                chunks.add(chunk);
                chunkIndex++;
            }
            
            // 计算下一个切片的起始位置（考虑重叠）
            paragraphIndex = calculateNextStartIndex(paragraphs, paragraphIndex, currentParagraphIndex, overlap);
        }
        
        return chunks;
    }
    
    /**
     * 提取段落标题（如果存在）
     */
    private String extractParagraphTitle(String paragraphText) {
        String[] lines = paragraphText.split("\n");
        if (lines.length > 0) {
            String firstLine = lines[0].trim();
            
            // 检查是否是标题格式
            if (firstLine.length() < 100 && // 标题通常较短
                (firstLine.matches("^[0-9]+\\..*") || // 数字开头
                 firstLine.matches("^[一二三四五六七八九十]+、.*") || // 中文数字开头
                 firstLine.matches("^[A-Z][a-z].*") || // 大写字母开头
                 firstLine.endsWith("：") || firstLine.endsWith(":"))) { // 冒号结尾
                return firstLine;
            }
        }
        return null;
    }
    
    /**
     * 计算下一个切片的起始段落索引（考虑重叠）
     */
    private int calculateNextStartIndex(List<Paragraph> paragraphs, int currentStart, int currentEnd, int overlap) {
        if (overlap <= 0 || currentEnd >= paragraphs.size()) {
            return currentEnd;
        }
        
        // 计算重叠的字符数
        int overlapChars = 0;
        int backtrackIndex = currentEnd - 1;
        
        while (backtrackIndex >= currentStart && overlapChars < overlap) {
            overlapChars += paragraphs.get(backtrackIndex).text.length();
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
                                    int chunkIndex, int startPosition, int endPosition,
                                    List<String> paragraphTitles) {
        Map<String, Object> chunkMetadata = new HashMap<>();
        chunkMetadata.put("documentTitle", metadata.getTitle());
        chunkMetadata.put("documentFilename", metadata.getFilename());
        chunkMetadata.put("chunkSize", content.length());
        chunkMetadata.put("strategy", getStrategyName());
        chunkMetadata.put("contentType", metadata.getContentType());
        chunkMetadata.put("paragraphCount", countParagraphs(content));
        
        if (!paragraphTitles.isEmpty()) {
            chunkMetadata.put("paragraphTitles", paragraphTitles);
        }
        
        // 使用第一个段落标题作为chunk标题
        String chunkTitle = paragraphTitles.isEmpty() ? null : paragraphTitles.get(0);
        
        return DocumentChunk.builder()
                .id(UUID.randomUUID().toString())
                .documentId(metadata.getId())
                .content(content)
                .chunkIndex(chunkIndex)
                .startPosition(startPosition)
                .endPosition(endPosition)
                .metadata(chunkMetadata)
                .title(chunkTitle)
                .type("paragraph")
                .importance(calculateImportance(content, paragraphTitles))
                .build();
    }
    
    /**
     * 计算内容中的段落数量
     */
    private int countParagraphs(String content) {
        return content.split(MULTIPLE_NEWLINES).length;
    }
    
    /**
     * 计算片段重要性评分
     */
    private double calculateImportance(String content, List<String> paragraphTitles) {
        double importance = 0.0;
        
        // 基础分数：基于段落完整性
        importance += 0.5;
        
        // 有标题的段落更重要
        if (!paragraphTitles.isEmpty()) {
            importance += 0.2;
        }
        
        // 内容长度加分
        importance += Math.min(content.length() / 1500.0, 0.2);
        
        // 关键词加分
        String lowerContent = content.toLowerCase();
        String[] keywords = {"摘要", "总结", "结论", "引言", "概述", "背景", "方法", "结果", "讨论"};
        for (String keyword : keywords) {
            if (lowerContent.contains(keyword)) {
                importance += 0.03;
            }
        }
        
        // 段落数量加分（多段落通常包含更丰富的信息）
        int paragraphCount = countParagraphs(content);
        importance += Math.min(paragraphCount / 5.0, 0.1);
        
        return Math.min(importance, 1.0);
    }
    
    @Override
    public String getStrategyName() {
        return "paragraph";
    }
    
    @Override
    public String getDescription() {
        return "段落切片策略，基于段落边界进行切分，保持段落完整性，适用于结构化文档";
    }
    
    /**
     * 段落数据结构
     */
    private static class Paragraph {
        final String text;
        final int start;
        final int end;
        
        Paragraph(String text, int start, int end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }
    }
}