package com.rag.knowledgebase.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 引用来源模型
 * 
 * 表示回答中引用的文档片段信息，用于来源追踪和溯源。
 * 提供完整的引用信息格式化和标注功能。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Citation {
    
    /**
     * 引用的文档ID
     */
    private String documentId;
    
    /**
     * 文档名称
     */
    private String documentName;
    
    /**
     * 引用的文档片段ID
     */
    private String chunkId;
    
    /**
     * 引用的文本内容
     */
    private String content;
    
    /**
     * 在原文档中的起始位置
     */
    private int startPosition;
    
    /**
     * 在原文档中的结束位置
     */
    private int endPosition;
    
    /**
     * 相关性评分
     */
    private float relevanceScore;
    
    /**
     * 页码（如果适用）
     */
    private Integer pageNumber;
    
    /**
     * 章节信息（如果有）
     */
    private String section;
    
    /**
     * 引用在回答中的位置标记
     */
    private String citationMark;
    
    /**
     * 是否为主要引用
     */
    private boolean isPrimary;
    
    /**
     * 引用创建时间
     */
    private LocalDateTime createdAt;
    
    /**
     * 引用类型（直接引用、间接引用、支持性引用等）
     */
    private CitationType citationType;
    
    /**
     * 引用在回答中的起始位置
     */
    private Integer answerStartPosition;
    
    /**
     * 引用在回答中的结束位置
     */
    private Integer answerEndPosition;
    
    /**
     * 引用的置信度
     */
    private Float confidence;
    
    /**
     * 额外的引用元数据
     */
    private Map<String, Object> metadata;
    
    /**
     * 引用类型枚举
     */
    public enum CitationType {
        DIRECT("直接引用"),
        INDIRECT("间接引用"),
        SUPPORTING("支持性引用"),
        CONTEXTUAL("上下文引用");
        
        private final String description;
        
        CitationType(String description) {
            this.description = description;
        }
        
        public String getDescription() {
            return description;
        }
    }
    
    /**
     * 格式化引用标记
     * 
     * @return 格式化的引用标记字符串
     */
    public String formatCitationMark() {
        if (StringUtils.hasText(citationMark)) {
            return citationMark;
        }
        
        StringBuilder mark = new StringBuilder();
        mark.append("[");
        
        if (StringUtils.hasText(documentName)) {
            // 提取文件名（去掉扩展名）
            String fileName = documentName;
            int dotIndex = fileName.lastIndexOf('.');
            if (dotIndex > 0) {
                fileName = fileName.substring(0, dotIndex);
            }
            mark.append(fileName);
        } else {
            mark.append("文档");
        }
        
        if (pageNumber != null && pageNumber > 0) {
            mark.append(", p.").append(pageNumber);
        }
        
        if (StringUtils.hasText(section)) {
            mark.append(", ").append(section);
        }
        
        mark.append("]");
        
        return mark.toString();
    }
    
    /**
     * 格式化详细引用信息
     * 
     * @return 格式化的详细引用信息
     */
    public String formatDetailedCitation() {
        StringBuilder citation = new StringBuilder();
        
        // 文档名称
        if (StringUtils.hasText(documentName)) {
            citation.append("来源: ").append(documentName);
        }
        
        // 页码信息
        if (pageNumber != null && pageNumber > 0) {
            citation.append(", 第").append(pageNumber).append("页");
        }
        
        // 章节信息
        if (StringUtils.hasText(section)) {
            citation.append(", ").append(section);
        }
        
        // 位置信息
        if (startPosition >= 0 && endPosition > startPosition) {
            citation.append(" (位置: ").append(startPosition).append("-").append(endPosition).append(")");
        }
        
        // 相关性评分
        if (relevanceScore > 0) {
            citation.append(" [相关性: ").append(String.format("%.2f", relevanceScore)).append("]");
        }
        
        return citation.toString();
    }
    
    /**
     * 获取引用内容摘要
     * 
     * @param maxLength 最大长度
     * @return 内容摘要
     */
    public String getContentSummary(int maxLength) {
        if (!StringUtils.hasText(content)) {
            return "";
        }
        
        if (content.length() <= maxLength) {
            return content;
        }
        
        // 截取内容并添加省略号
        String summary = content.substring(0, maxLength - 3);
        
        // 尝试在单词边界截断
        int lastSpace = summary.lastIndexOf(' ');
        if (lastSpace > maxLength / 2) {
            summary = summary.substring(0, lastSpace);
        }
        
        return summary + "...";
    }
    
    /**
     * 检查引用是否有效
     * 
     * @return 是否有效
     */
    public boolean isValid() {
        return StringUtils.hasText(documentId) && 
               StringUtils.hasText(chunkId) && 
               StringUtils.hasText(content) &&
               relevanceScore >= 0;
    }
    
    /**
     * 创建引用的HTML格式
     * 
     * @return HTML格式的引用
     */
    public String toHtml() {
        StringBuilder html = new StringBuilder();
        
        html.append("<span class=\"citation\"");
        
        if (isPrimary) {
            html.append(" data-primary=\"true\"");
        }
        
        html.append(" data-document-id=\"").append(documentId).append("\"");
        html.append(" data-chunk-id=\"").append(chunkId).append("\"");
        html.append(" data-score=\"").append(relevanceScore).append("\"");
        
        if (citationType != null) {
            html.append(" data-type=\"").append(citationType.name().toLowerCase()).append("\"");
        }
        
        html.append(" title=\"").append(formatDetailedCitation()).append("\">");
        html.append(formatCitationMark());
        html.append("</span>");
        
        return html.toString();
    }
    
    /**
     * 创建引用的Markdown格式
     * 
     * @return Markdown格式的引用
     */
    public String toMarkdown() {
        StringBuilder markdown = new StringBuilder();
        
        markdown.append("[").append(formatCitationMark()).append("]");
        markdown.append("(#citation-").append(chunkId).append(" \"");
        markdown.append(formatDetailedCitation()).append("\")");
        
        return markdown.toString();
    }
}