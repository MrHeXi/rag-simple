package com.rag.knowledgebase.service;

import com.rag.knowledgebase.model.Citation;
import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.RetrievalResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 引用追踪服务
 * 
 * 负责从回答中提取引用信息，创建回答与文档片段的关联逻辑，
 * 实现引用信息的格式化和标注功能。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CitationService {
    
    // 各种引用标记的正则表达式模式
    private static final Pattern CITATION_PATTERN = Pattern.compile("\\[文档片段\\s*(\\d+)\\]");
    private static final Pattern REFERENCE_PATTERN = Pattern.compile("\\(参考文档\\s*(\\d+)\\)");
    private static final Pattern SOURCE_PATTERN = Pattern.compile("\\[来源:\\s*([^\\]]+)\\]");
    private static final Pattern PAGE_PATTERN = Pattern.compile("第\\s*(\\d+)\\s*页");
    
    /**
     * 从回答中提取引用信息
     * 
     * @param answer 生成的回答内容
     * @param retrievalResults 检索结果列表
     * @return 提取的引用信息列表
     */
    public List<Citation> extractCitations(String answer, List<RetrievalResult> retrievalResults) {
        if (!StringUtils.hasText(answer) || retrievalResults == null || retrievalResults.isEmpty()) {
            log.debug("回答为空或无检索结果，无法提取引用信息");
            return Collections.emptyList();
        }
        
        log.debug("开始提取引用信息，回答长度: {}, 检索结果数量: {}", answer.length(), retrievalResults.size());
        
        List<Citation> citations = new ArrayList<>();
        
        try {
            // 1. 提取明确的引用标记
            citations.addAll(extractExplicitCitations(answer, retrievalResults));
            
            // 2. 如果没有明确引用，创建隐式引用
            if (citations.isEmpty()) {
                citations.addAll(createImplicitCitations(answer, retrievalResults));
            }
            
            // 3. 增强引用信息
            enhanceCitations(citations, answer);
            
            // 4. 排序和去重
            citations = deduplicateAndSort(citations);
            
            log.info("成功提取 {} 个引用信息", citations.size());
            
        } catch (Exception e) {
            log.error("提取引用信息时发生异常", e);
            // 返回基础引用信息，不抛出异常
            return createBasicCitations(retrievalResults);
        }
        
        return citations;
    }
    
    /**
     * 提取明确的引用标记
     */
    private List<Citation> extractExplicitCitations(String answer, List<RetrievalResult> retrievalResults) {
        List<Citation> citations = new ArrayList<>();
        
        // 提取 [文档片段 X] 格式的引用
        Matcher citationMatcher = CITATION_PATTERN.matcher(answer);
        while (citationMatcher.find()) {
            int citationNumber = Integer.parseInt(citationMatcher.group(1));
            int sourceIndex = citationNumber - 1;
            
            if (sourceIndex >= 0 && sourceIndex < retrievalResults.size()) {
                Citation citation = createCitationFromResult(
                    retrievalResults.get(sourceIndex), 
                    citationMatcher.group(0),
                    Citation.CitationType.DIRECT,
                    citationMatcher.start(),
                    citationMatcher.end()
                );
                citations.add(citation);
            }
        }
        
        // 提取 (参考文档 X) 格式的引用
        Matcher referenceMatcher = REFERENCE_PATTERN.matcher(answer);
        while (referenceMatcher.find()) {
            int referenceNumber = Integer.parseInt(referenceMatcher.group(1));
            int sourceIndex = referenceNumber - 1;
            
            if (sourceIndex >= 0 && sourceIndex < retrievalResults.size()) {
                Citation citation = createCitationFromResult(
                    retrievalResults.get(sourceIndex), 
                    referenceMatcher.group(0),
                    Citation.CitationType.SUPPORTING,
                    referenceMatcher.start(),
                    referenceMatcher.end()
                );
                citations.add(citation);
            }
        }
        
        // 提取 [来源: 文档名] 格式的引用
        Matcher sourceMatcher = SOURCE_PATTERN.matcher(answer);
        while (sourceMatcher.find()) {
            String sourceName = sourceMatcher.group(1);
            
            // 查找匹配的检索结果
            Optional<RetrievalResult> matchingResult = retrievalResults.stream()
                .filter(result -> result.getDocumentMetadata() != null && 
                        sourceName.contains(result.getDocumentMetadata().getFilename()))
                .findFirst();
            
            if (matchingResult.isPresent()) {
                Citation citation = createCitationFromResult(
                    matchingResult.get(), 
                    sourceMatcher.group(0),
                    Citation.CitationType.INDIRECT,
                    sourceMatcher.start(),
                    sourceMatcher.end()
                );
                citations.add(citation);
            }
        }
        
        return citations;
    }
    
    /**
     * 创建隐式引用（当回答中没有明确引用标记时）
     */
    private List<Citation> createImplicitCitations(String answer, List<RetrievalResult> retrievalResults) {
        List<Citation> citations = new ArrayList<>();
        
        // 基于内容相似度创建隐式引用
        for (int i = 0; i < Math.min(retrievalResults.size(), 3); i++) {
            RetrievalResult result = retrievalResults.get(i);
            
            // 检查回答中是否包含检索结果的关键内容
            if (hasContentOverlap(answer, result.getChunk().getContent())) {
                Citation citation = createCitationFromResult(
                    result, 
                    "(隐式引用 " + (i + 1) + ")",
                    Citation.CitationType.CONTEXTUAL,
                    null,
                    null
                );
                citation.setConfidence(calculateContentSimilarity(answer, result.getChunk().getContent()));
                citations.add(citation);
            }
        }
        
        return citations;
    }
    
    /**
     * 从检索结果创建引用对象
     */
    private Citation createCitationFromResult(RetrievalResult result, String citationMark, 
                                           Citation.CitationType citationType, 
                                           Integer answerStartPos, Integer answerEndPos) {
        DocumentChunk chunk = result.getChunk();
        DocumentMetadata metadata = result.getDocumentMetadata();
        
        Citation.CitationBuilder builder = Citation.builder()
                .documentId(chunk.getDocumentId())
                .chunkId(chunk.getId())
                .content(chunk.getContent())
                .startPosition(chunk.getStartPosition())
                .endPosition(chunk.getEndPosition())
                .relevanceScore(result.getScore())
                .citationMark(citationMark)
                .citationType(citationType)
                .answerStartPosition(answerStartPos)
                .answerEndPosition(answerEndPos)
                .createdAt(LocalDateTime.now())
                .isPrimary(result.getRank() <= 3);
        
        if (metadata != null) {
            builder.documentName(metadata.getFilename());
        }
        
        // 从chunk元数据中提取页码和章节信息
        if (chunk.getMetadata() != null) {
            Object pageObj = chunk.getMetadata().get("page");
            if (pageObj instanceof Number) {
                builder.pageNumber(((Number) pageObj).intValue());
            }
            
            Object sectionObj = chunk.getMetadata().get("section");
            if (sectionObj instanceof String) {
                builder.section((String) sectionObj);
            }
        }
        
        return builder.build();
    }
    
    /**
     * 增强引用信息
     */
    private void enhanceCitations(List<Citation> citations, String answer) {
        for (Citation citation : citations) {
            // 提取页码信息（如果回答中提到）
            if (citation.getPageNumber() == null) {
                Integer pageNumber = extractPageNumber(answer, citation);
                if (pageNumber != null) {
                    citation.setPageNumber(pageNumber);
                }
            }
            
            // 计算置信度（如果还没有）
            if (citation.getConfidence() == null) {
                float confidence = calculateCitationConfidence(citation, answer);
                citation.setConfidence(confidence);
            }
            
            // 设置引用元数据
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("extraction_method", citation.getCitationType().name());
            metadata.put("answer_length", answer.length());
            metadata.put("content_length", citation.getContent().length());
            metadata.put("has_explicit_mark", citation.getAnswerStartPosition() != null);
            citation.setMetadata(metadata);
        }
    }
    
    /**
     * 去重和排序引用
     */
    private List<Citation> deduplicateAndSort(List<Citation> citations) {
        // 按chunkId去重
        Map<String, Citation> uniqueCitations = new LinkedHashMap<>();
        
        for (Citation citation : citations) {
            String key = citation.getChunkId();
            Citation existing = uniqueCitations.get(key);
            
            if (existing == null || citation.getRelevanceScore() > existing.getRelevanceScore()) {
                uniqueCitations.put(key, citation);
            }
        }
        
        // 按相关性评分和类型排序
        return uniqueCitations.values().stream()
                .sorted((a, b) -> {
                    // 首先按类型排序（直接引用优先）
                    int typeCompare = Integer.compare(
                        getCitationTypePriority(a.getCitationType()),
                        getCitationTypePriority(b.getCitationType())
                    );
                    
                    if (typeCompare != 0) {
                        return typeCompare;
                    }
                    
                    // 然后按相关性评分排序
                    return Float.compare(b.getRelevanceScore(), a.getRelevanceScore());
                })
                .collect(Collectors.toList());
    }
    
    /**
     * 获取引用类型的优先级
     */
    private int getCitationTypePriority(Citation.CitationType type) {
        switch (type) {
            case DIRECT: return 1;
            case INDIRECT: return 2;
            case SUPPORTING: return 3;
            case CONTEXTUAL: return 4;
            default: return 5;
        }
    }
    
    /**
     * 创建基础引用信息（作为后备方案）
     */
    private List<Citation> createBasicCitations(List<RetrievalResult> retrievalResults) {
        return retrievalResults.stream()
                .limit(3) // 最多3个基础引用
                .map(result -> createCitationFromResult(
                    result, 
                    "(基础引用)",
                    Citation.CitationType.CONTEXTUAL,
                    null,
                    null
                ))
                .collect(Collectors.toList());
    }
    
    /**
     * 检查内容重叠
     */
    private boolean hasContentOverlap(String answer, String chunkContent) {
        if (!StringUtils.hasText(answer) || !StringUtils.hasText(chunkContent)) {
            return false;
        }
        
        // 简单的关键词重叠检测
        String[] answerWords = answer.toLowerCase().split("\\s+");
        String chunkLower = chunkContent.toLowerCase();
        
        int overlapCount = 0;
        for (String word : answerWords) {
            if (word.length() > 3 && chunkLower.contains(word)) {
                overlapCount++;
            }
        }
        
        // 如果有超过20%的关键词重叠，认为有内容关联
        return overlapCount > answerWords.length * 0.2;
    }
    
    /**
     * 计算内容相似度
     */
    private float calculateContentSimilarity(String answer, String chunkContent) {
        if (!StringUtils.hasText(answer) || !StringUtils.hasText(chunkContent)) {
            return 0.0f;
        }
        
        String[] answerWords = answer.toLowerCase().split("\\s+");
        String[] chunkWords = chunkContent.toLowerCase().split("\\s+");
        
        Set<String> answerWordSet = new HashSet<>(Arrays.asList(answerWords));
        Set<String> chunkWordSet = new HashSet<>(Arrays.asList(chunkWords));
        
        // 计算Jaccard相似度
        Set<String> intersection = new HashSet<>(answerWordSet);
        intersection.retainAll(chunkWordSet);
        
        Set<String> union = new HashSet<>(answerWordSet);
        union.addAll(chunkWordSet);
        
        return union.isEmpty() ? 0.0f : (float) intersection.size() / union.size();
    }
    
    /**
     * 从回答中提取页码信息
     */
    private Integer extractPageNumber(String answer, Citation citation) {
        // 在引用附近查找页码信息
        if (citation.getAnswerStartPosition() != null) {
            int start = Math.max(0, citation.getAnswerStartPosition() - 50);
            int end = Math.min(answer.length(), citation.getAnswerEndPosition() + 50);
            String context = answer.substring(start, end);
            
            Matcher pageMatcher = PAGE_PATTERN.matcher(context);
            if (pageMatcher.find()) {
                return Integer.parseInt(pageMatcher.group(1));
            }
        }
        
        return null;
    }
    
    /**
     * 计算引用置信度
     */
    private float calculateCitationConfidence(Citation citation, String answer) {
        float confidence = 0.5f; // 基础置信度
        
        // 基于引用类型调整
        switch (citation.getCitationType()) {
            case DIRECT:
                confidence += 0.3f;
                break;
            case INDIRECT:
                confidence += 0.2f;
                break;
            case SUPPORTING:
                confidence += 0.1f;
                break;
            case CONTEXTUAL:
                confidence += 0.0f;
                break;
        }
        
        // 基于相关性评分调整
        confidence += citation.getRelevanceScore() * 0.2f;
        
        // 基于内容相似度调整
        float contentSim = calculateContentSimilarity(answer, citation.getContent());
        confidence += contentSim * 0.1f;
        
        // 基于是否为主要引用调整
        if (citation.isPrimary()) {
            confidence += 0.1f;
        }
        
        return Math.max(0.0f, Math.min(1.0f, confidence));
    }
    
    /**
     * 格式化引用列表为文本
     * 
     * @param citations 引用列表
     * @param format 格式类型（text, html, markdown）
     * @return 格式化的引用文本
     */
    public String formatCitations(List<Citation> citations, String format) {
        if (citations == null || citations.isEmpty()) {
            return "";
        }
        
        StringBuilder formatted = new StringBuilder();
        
        switch (format.toLowerCase()) {
            case "html":
                formatted.append("<div class=\"citations\">\n");
                formatted.append("<h4>参考来源：</h4>\n");
                formatted.append("<ul>\n");
                for (Citation citation : citations) {
                    formatted.append("<li>").append(citation.toHtml()).append("</li>\n");
                }
                formatted.append("</ul>\n");
                formatted.append("</div>");
                break;
                
            case "markdown":
                formatted.append("## 参考来源\n\n");
                for (int i = 0; i < citations.size(); i++) {
                    Citation citation = citations.get(i);
                    formatted.append(i + 1).append(". ").append(citation.toMarkdown()).append("\n");
                }
                break;
                
            default: // text
                formatted.append("参考来源：\n");
                for (int i = 0; i < citations.size(); i++) {
                    Citation citation = citations.get(i);
                    formatted.append(i + 1).append(". ").append(citation.formatDetailedCitation()).append("\n");
                }
                break;
        }
        
        return formatted.toString();
    }
    
    /**
     * 验证引用的完整性
     * 
     * @param citations 引用列表
     * @return 验证结果
     */
    public CitationValidationResult validateCitations(List<Citation> citations) {
        if (citations == null || citations.isEmpty()) {
            return CitationValidationResult.builder()
                    .isValid(false)
                    .totalCitations(0)
                    .validCitations(0)
                    .issues(Collections.singletonList("没有找到任何引用"))
                    .build();
        }
        
        List<String> issues = new ArrayList<>();
        int validCount = 0;
        
        for (Citation citation : citations) {
            if (citation.isValid()) {
                validCount++;
            } else {
                if (!StringUtils.hasText(citation.getDocumentId())) {
                    issues.add("引用缺少文档ID: " + citation.getChunkId());
                }
                if (!StringUtils.hasText(citation.getContent())) {
                    issues.add("引用缺少内容: " + citation.getChunkId());
                }
                if (citation.getRelevanceScore() < 0) {
                    issues.add("引用相关性评分无效: " + citation.getChunkId());
                }
            }
        }
        
        return CitationValidationResult.builder()
                .isValid(issues.isEmpty())
                .totalCitations(citations.size())
                .validCitations(validCount)
                .issues(issues)
                .completenessScore((float) validCount / citations.size())
                .build();
    }
    
    /**
     * 处理缺失引用信息的情况
     * 
     * @param answer 生成的回答内容
     * @param retrievalResults 检索结果列表
     * @return 处理后的回答和引用信息
     */
    public AnswerWithCitationHandling handleMissingCitations(String answer, List<RetrievalResult> retrievalResults) {
        if (!StringUtils.hasText(answer)) {
            log.warn("回答内容为空，无法处理引用信息");
            return AnswerWithCitationHandling.builder()
                    .processedAnswer("[无法生成回答]")
                    .citations(Collections.emptyList())
                    .hasUntraceableContent(true)
                    .untraceableSegments(Collections.singletonList("整个回答内容"))
                    .citationCoverage(0.0f)
                    .build();
        }
        
        try {
            // 1. 提取现有引用
            List<Citation> citations = extractCitations(answer, retrievalResults);
            
            // 2. 分析回答内容的可追溯性
            CitationCoverageAnalysis coverage = analyzeCitationCoverage(answer, citations, retrievalResults);
            
            // 3. 标注无法溯源的内容
            String processedAnswer = annotateUntraceableContent(answer, coverage);
            
            // 4. 为缺失引用的部分创建占位符引用
            List<Citation> enhancedCitations = createPlaceholderCitations(citations, coverage, retrievalResults);
            
            return AnswerWithCitationHandling.builder()
                    .processedAnswer(processedAnswer)
                    .citations(enhancedCitations)
                    .hasUntraceableContent(!coverage.getUntraceableSegments().isEmpty())
                    .untraceableSegments(coverage.getUntraceableSegments())
                    .citationCoverage(coverage.getCoveragePercentage())
                    .coverageAnalysis(coverage)
                    .build();
                    
        } catch (Exception e) {
            log.error("处理缺失引用信息时发生异常", e);
            
            // 返回带有错误标注的回答
            return AnswerWithCitationHandling.builder()
                    .processedAnswer(answer + " [注意：引用信息处理失败，内容可能无法完全溯源]")
                    .citations(createBasicCitations(retrievalResults))
                    .hasUntraceableContent(true)
                    .untraceableSegments(Collections.singletonList("引用处理异常"))
                    .citationCoverage(0.0f)
                    .build();
        }
    }
    
    /**
     * 分析引用覆盖情况
     */
    private CitationCoverageAnalysis analyzeCitationCoverage(String answer, List<Citation> citations, 
                                                           List<RetrievalResult> retrievalResults) {
        List<String> sentences = splitIntoSentences(answer);
        List<String> traceableSegments = new ArrayList<>();
        List<String> untraceableSegments = new ArrayList<>();
        
        for (String sentence : sentences) {
            boolean isTraceable = false;
            
            // 检查句子是否有明确的引用标记
            for (Citation citation : citations) {
                if (citation.getAnswerStartPosition() != null && citation.getAnswerEndPosition() != null) {
                    // 检查句子是否在引用范围内
                    if (isSentenceInCitationRange(sentence, answer, citation)) {
                        isTraceable = true;
                        break;
                    }
                }
            }
            
            // 如果没有明确引用，检查内容相似度
            if (!isTraceable) {
                for (RetrievalResult result : retrievalResults) {
                    if (hasContentOverlap(sentence, result.getChunk().getContent())) {
                        float similarity = calculateContentSimilarity(sentence, result.getChunk().getContent());
                        if (similarity > 0.3f) { // 相似度阈值
                            isTraceable = true;
                            break;
                        }
                    }
                }
            }
            
            if (isTraceable) {
                traceableSegments.add(sentence);
            } else {
                untraceableSegments.add(sentence);
            }
        }
        
        float coveragePercentage = sentences.isEmpty() ? 0.0f : 
                (float) traceableSegments.size() / sentences.size();
        
        return CitationCoverageAnalysis.builder()
                .totalSegments(sentences.size())
                .traceableSegments(traceableSegments)
                .untraceableSegments(untraceableSegments)
                .coveragePercentage(coveragePercentage)
                .analysisMethod("sentence-based")
                .build();
    }
    
    /**
     * 标注无法溯源的内容
     */
    private String annotateUntraceableContent(String answer, CitationCoverageAnalysis coverage) {
        if (coverage.getUntraceableSegments().isEmpty()) {
            return answer;
        }
        
        StringBuilder annotatedAnswer = new StringBuilder(answer);
        
        // 为无法溯源的句子添加标注
        for (String untraceableSegment : coverage.getUntraceableSegments()) {
            String trimmedSegment = untraceableSegment.trim();
            if (StringUtils.hasText(trimmedSegment)) {
                int index = annotatedAnswer.indexOf(trimmedSegment);
                if (index != -1) {
                    // 在句子后添加无法溯源标注
                    String annotation = " [注：此部分信息无法溯源]";
                    annotatedAnswer.insert(index + trimmedSegment.length(), annotation);
                }
            }
        }
        
        // 如果覆盖率很低，在回答开头添加总体警告
        if (coverage.getCoveragePercentage() < 0.5f) {
            String warning = "[警告：本回答中超过50%的内容无法提供可靠来源，请谨慎参考] ";
            annotatedAnswer.insert(0, warning);
        }
        
        return annotatedAnswer.toString();
    }
    
    /**
     * 为缺失引用的部分创建占位符引用
     */
    private List<Citation> createPlaceholderCitations(List<Citation> existingCitations, 
                                                    CitationCoverageAnalysis coverage,
                                                    List<RetrievalResult> retrievalResults) {
        List<Citation> enhancedCitations = new ArrayList<>(existingCitations);
        
        // 如果有无法溯源的内容，创建占位符引用
        if (!coverage.getUntraceableSegments().isEmpty()) {
            Citation placeholderCitation = Citation.builder()
                    .documentId("UNTRACEABLE")
                    .documentName("无法溯源")
                    .chunkId("PLACEHOLDER-" + UUID.randomUUID().toString())
                    .content("此部分内容无法追溯到具体的文档来源")
                    .startPosition(-1)
                    .endPosition(-1)
                    .relevanceScore(0.0f)
                    .citationMark("[无法溯源]")
                    .citationType(Citation.CitationType.CONTEXTUAL)
                    .confidence(0.0f)
                    .isPrimary(false)
                    .createdAt(LocalDateTime.now())
                    .build();
            
            // 设置占位符引用的元数据
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("is_placeholder", true);
            metadata.put("untraceable_segments_count", coverage.getUntraceableSegments().size());
            metadata.put("coverage_percentage", coverage.getCoveragePercentage());
            placeholderCitation.setMetadata(metadata);
            
            enhancedCitations.add(placeholderCitation);
        }
        
        return enhancedCitations;
    }
    
    /**
     * 验证引用信息的完整性和准确性
     * 
     * @param answer 回答内容
     * @param citations 引用列表
     * @param retrievalResults 检索结果
     * @return 详细的验证结果
     */
    public DetailedCitationValidation validateCitationIntegrity(String answer, List<Citation> citations, 
                                                              List<RetrievalResult> retrievalResults) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        
        // 1. 基础验证
        if (!StringUtils.hasText(answer)) {
            errors.add("回答内容为空");
        }
        
        if (citations == null || citations.isEmpty()) {
            warnings.add("没有找到任何引用信息");
        }
        
        if (retrievalResults == null || retrievalResults.isEmpty()) {
            errors.add("没有检索结果可供引用");
        }
        
        // 2. 引用完整性验证
        int validCitations = 0;
        int invalidCitations = 0;
        
        if (citations != null) {
            for (Citation citation : citations) {
                if (citation.isValid()) {
                    validCitations++;
                    
                    // 验证引用是否对应有效的检索结果
                    boolean hasMatchingResult = retrievalResults != null && retrievalResults.stream()
                            .anyMatch(result -> result.getChunk().getId().equals(citation.getChunkId()));
                    
                    if (!hasMatchingResult && !"UNTRACEABLE".equals(citation.getDocumentId())) {
                        warnings.add("引用 " + citation.getChunkId() + " 没有对应的检索结果");
                    }
                } else {
                    invalidCitations++;
                    errors.add("无效引用: " + citation.getChunkId());
                }
            }
        }
        
        // 3. 覆盖率分析
        CitationCoverageAnalysis coverage = null;
        if (StringUtils.hasText(answer) && citations != null) {
            coverage = analyzeCitationCoverage(answer, citations, retrievalResults != null ? retrievalResults : Collections.emptyList());
            
            if (coverage.getCoveragePercentage() < 0.3f) {
                warnings.add("引用覆盖率过低 (" + String.format("%.1f", coverage.getCoveragePercentage() * 100) + "%)");
                suggestions.add("考虑增加更多引用或改进内容与来源的匹配");
            }
        }
        
        // 4. 引用质量评估
        if (citations != null && !citations.isEmpty()) {
            long directCitations = citations.stream()
                    .filter(c -> c.getCitationType() == Citation.CitationType.DIRECT)
                    .count();
            
            if (directCitations == 0) {
                suggestions.add("建议增加直接引用以提高回答的可信度");
            }
            
            // 检查引用的相关性评分
            double avgRelevanceScore = citations.stream()
                    .mapToDouble(Citation::getRelevanceScore)
                    .average()
                    .orElse(0.0);
            
            if (avgRelevanceScore < 0.5) {
                warnings.add("引用的平均相关性评分较低 (" + String.format("%.2f", avgRelevanceScore) + ")");
            }
        }
        
        // 5. 计算总体质量评分
        float qualityScore = calculateCitationQualityScore(validCitations, invalidCitations, coverage);
        
        return DetailedCitationValidation.builder()
                .isValid(errors.isEmpty())
                .qualityScore(qualityScore)
                .totalCitations(citations != null ? citations.size() : 0)
                .validCitations(validCitations)
                .invalidCitations(invalidCitations)
                .errors(errors)
                .warnings(warnings)
                .suggestions(suggestions)
                .coverageAnalysis(coverage)
                .build();
    }
    
    /**
     * 计算引用质量评分
     */
    private float calculateCitationQualityScore(int validCitations, int invalidCitations, 
                                              CitationCoverageAnalysis coverage) {
        float score = 0.0f;
        
        // 基于有效引用数量 (40%)
        if (validCitations > 0) {
            float validityRatio = (float) validCitations / (validCitations + invalidCitations);
            score += validityRatio * 0.4f;
        }
        
        // 基于覆盖率 (40%)
        if (coverage != null) {
            score += coverage.getCoveragePercentage() * 0.4f;
        }
        
        // 基于引用数量适中性 (20%)
        if (validCitations >= 1 && validCitations <= 5) {
            score += 0.2f;
        } else if (validCitations > 5) {
            score += 0.1f; // 引用过多可能影响阅读体验
        }
        
        return Math.max(0.0f, Math.min(1.0f, score));
    }
    
    /**
     * 将文本分割为句子
     */
    private List<String> splitIntoSentences(String text) {
        if (!StringUtils.hasText(text)) {
            return Collections.emptyList();
        }
        
        // 简单的句子分割（基于中文标点符号）
        String[] sentences = text.split("[。！？；]");
        return Arrays.stream(sentences)
                .map(String::trim)
                .filter(StringUtils::hasText)
                .collect(Collectors.toList());
    }
    
    /**
     * 检查句子是否在引用范围内
     */
    private boolean isSentenceInCitationRange(String sentence, String fullAnswer, Citation citation) {
        if (citation.getAnswerStartPosition() == null || citation.getAnswerEndPosition() == null) {
            return false;
        }
        
        int sentenceStart = fullAnswer.indexOf(sentence.trim());
        if (sentenceStart == -1) {
            return false;
        }
        
        int sentenceEnd = sentenceStart + sentence.trim().length();
        
        // 检查句子是否与引用范围有重叠
        return !(sentenceEnd <= citation.getAnswerStartPosition() || 
                sentenceStart >= citation.getAnswerEndPosition());
    }
    
    /**
     * 引用覆盖率分析结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class CitationCoverageAnalysis {
        private int totalSegments;
        private List<String> traceableSegments;
        private List<String> untraceableSegments;
        private float coveragePercentage;
        private String analysisMethod;
    }
    
    /**
     * 带引用处理的回答结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class AnswerWithCitationHandling {
        private String processedAnswer;
        private List<Citation> citations;
        private boolean hasUntraceableContent;
        private List<String> untraceableSegments;
        private float citationCoverage;
        private CitationCoverageAnalysis coverageAnalysis;
    }
    
    /**
     * 详细的引用验证结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class DetailedCitationValidation {
        private boolean isValid;
        private float qualityScore;
        private int totalCitations;
        private int validCitations;
        private int invalidCitations;
        private List<String> errors;
        private List<String> warnings;
        private List<String> suggestions;
        private CitationCoverageAnalysis coverageAnalysis;
    }
    
    /**
     * 引用验证结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class CitationValidationResult {
        private boolean isValid;
        private int totalCitations;
        private int validCitations;
        private List<String> issues;
        private float completenessScore;
    }
}