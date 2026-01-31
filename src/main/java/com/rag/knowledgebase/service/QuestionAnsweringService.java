package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.Citation;
import com.rag.knowledgebase.model.RetrievalResult;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 问答引擎服务
 * 
 * 负责调用本地LLM生成回答，实现上下文组装、提示词构建和流式回答生成。
 * 支持来源追踪和引用信息提取。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionAnsweringService {
    
    private final OllamaService ollamaService;
    private final RAGConfiguration ragConfiguration;
    
    // 引用标记的正则表达式模式
    private static final Pattern CITATION_PATTERN = Pattern.compile("\\[文档片段\\s*(\\d+)\\]");
    
    /**
     * 生成问题的回答
     * 
     * @param question 用户问题
     * @param context 检索到的相关文档上下文
     * @return 流式回答内容
     * @throws RAGException 当回答生成失败时抛出
     */
    public Flux<String> generateAnswer(String question, String context) {
        if (!StringUtils.hasText(question)) {
            return Flux.error(new RAGException(ErrorCode.LLM_UNAVAILABLE, "问题不能为空"));
        }
        
        log.debug("开始生成回答，问题长度: {}, 上下文长度: {}", 
                question.length(), context != null ? context.length() : 0);
        
        try {
            // 构建提示词
            String prompt = buildPrompt(question, context);
            
            log.debug("构建的提示词长度: {}", prompt.length());
            
            // 调用LLM生成流式回答
            return ollamaService.generateCompletion(prompt, ragConfiguration.getLlmModel())
                    .doOnNext(response -> log.trace("接收到回答片段: {}", response))
                    .doOnComplete(() -> log.debug("回答生成完成"))
                    .onErrorMap(Exception.class, e -> {
                        if (e instanceof RAGException) {
                            return e;
                        }
                        log.error("回答生成过程中发生异常", e);
                        return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                                String.format("回答生成失败: %s", e.getMessage()));
                    });
            
        } catch (Exception e) {
            log.error("构建提示词或启动回答生成时发生异常", e);
            return Flux.error(new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    String.format("回答生成失败: %s", e.getMessage())));
        }
    }
    
    /**
     * 从回答中提取引用信息
     * 
     * @param answer 生成的回答内容
     * @param sources 检索结果列表
     * @return 引用信息列表
     */
    public List<Citation> extractCitations(String answer, List<RetrievalResult> sources) {
        List<Citation> citations = new ArrayList<>();
        
        if (!StringUtils.hasText(answer) || sources == null || sources.isEmpty()) {
            log.debug("回答为空或无检索结果，无法提取引用信息");
            return citations;
        }
        
        log.debug("开始提取引用信息，回答长度: {}, 检索结果数量: {}", answer.length(), sources.size());
        
        try {
            // 查找回答中的引用标记
            Matcher matcher = CITATION_PATTERN.matcher(answer);
            
            while (matcher.find()) {
                String citationNumberStr = matcher.group(1);
                int citationNumber = Integer.parseInt(citationNumberStr);
                
                // 引用编号从1开始，数组索引从0开始
                int sourceIndex = citationNumber - 1;
                
                if (sourceIndex >= 0 && sourceIndex < sources.size()) {
                    RetrievalResult source = sources.get(sourceIndex);
                    
                    Citation citation = Citation.builder()
                            .documentId(source.getChunk().getDocumentId())
                            .documentName(source.getDocumentMetadata() != null ? 
                                    source.getDocumentMetadata().getFilename() : "未知文档")
                            .chunkId(source.getChunk().getId())
                            .content(source.getChunk().getContent())
                            .startPosition(source.getChunk().getStartPosition())
                            .endPosition(source.getChunk().getEndPosition())
                            .relevanceScore(source.getScore())
                            .citationMark("[文档片段 " + citationNumber + "]")
                            .isPrimary(sourceIndex < 3) // 前3个结果标记为主要引用
                            .build();
                    
                    citations.add(citation);
                    
                    log.trace("提取到引用: 文档片段 {}, 文档: {}", citationNumber, citation.getDocumentName());
                } else {
                    log.warn("引用编号 {} 超出检索结果范围 (0-{})", citationNumber, sources.size() - 1);
                }
            }
            
            // 如果回答中没有明确的引用标记，但有检索结果，则将所有检索结果作为潜在引用
            if (citations.isEmpty() && !sources.isEmpty()) {
                log.debug("回答中未找到明确引用标记，将检索结果作为潜在引用");
                
                for (int i = 0; i < Math.min(sources.size(), 3); i++) { // 最多3个潜在引用
                    RetrievalResult source = sources.get(i);
                    
                    Citation citation = Citation.builder()
                            .documentId(source.getChunk().getDocumentId())
                            .documentName(source.getDocumentMetadata() != null ? 
                                    source.getDocumentMetadata().getFilename() : "未知文档")
                            .chunkId(source.getChunk().getId())
                            .content(source.getChunk().getContent())
                            .startPosition(source.getChunk().getStartPosition())
                            .endPosition(source.getChunk().getEndPosition())
                            .relevanceScore(source.getScore())
                            .citationMark("(参考文档 " + (i + 1) + ")")
                            .isPrimary(i == 0) // 第一个结果标记为主要引用
                            .build();
                    
                    citations.add(citation);
                }
            }
            
            log.info("成功提取 {} 个引用信息", citations.size());
            
        } catch (Exception e) {
            log.error("提取引用信息时发生异常", e);
            // 不抛出异常，返回空列表，因为引用提取失败不应该影响回答生成
        }
        
        return citations;
    }
    
    /**
     * 构建LLM提示词
     * 
     * @param question 用户问题
     * @param context 检索到的文档上下文
     * @return 构建好的提示词
     */
    private String buildPrompt(String question, String context) {
        StringBuilder promptBuilder = new StringBuilder();
        
        // 系统角色定义
        promptBuilder.append("你是一个专业的知识问答助手。请根据提供的文档内容回答用户的问题。\n\n");
        
        // 回答要求
        promptBuilder.append("回答要求：\n");
        promptBuilder.append("1. 仅基于提供的文档内容进行回答，不要添加文档中没有的信息\n");
        promptBuilder.append("2. 如果文档中没有相关信息，请明确说明无法找到相关内容\n");
        promptBuilder.append("3. 回答要准确、简洁、有条理\n");
        promptBuilder.append("4. 当引用文档内容时，请使用 [文档片段 X] 的格式标注来源\n");
        promptBuilder.append("5. 优先使用相关性更高的文档片段内容\n\n");
        
        // 提供文档上下文
        if (StringUtils.hasText(context)) {
            promptBuilder.append("相关文档内容：\n");
            promptBuilder.append(context);
            promptBuilder.append("\n");
        } else {
            promptBuilder.append("注意：未找到相关文档内容，请告知用户无法找到相关信息。\n\n");
        }
        
        // 用户问题
        promptBuilder.append("用户问题：");
        promptBuilder.append(question);
        promptBuilder.append("\n\n");
        
        // 回答开始提示
        promptBuilder.append("请基于上述文档内容回答用户问题：\n");
        
        return promptBuilder.toString();
    }
    
    /**
     * 验证回答质量
     * 
     * @param answer 生成的回答
     * @param question 原始问题
     * @param context 使用的上下文
     * @return 质量评估结果
     */
    public AnswerQuality validateAnswerQuality(String answer, String question, String context) {
        if (!StringUtils.hasText(answer)) {
            return AnswerQuality.builder()
                    .isValid(false)
                    .confidence(0.0f)
                    .reason("回答为空")
                    .build();
        }
        
        float confidence = 0.5f; // 基础置信度
        StringBuilder reasonBuilder = new StringBuilder();
        
        // 检查回答长度合理性
        if (answer.length() < 10) {
            confidence -= 0.2f;
            reasonBuilder.append("回答过短; ");
        } else if (answer.length() > 2000) {
            confidence -= 0.1f;
            reasonBuilder.append("回答过长; ");
        } else {
            confidence += 0.1f;
        }
        
        // 检查是否包含引用标记
        if (CITATION_PATTERN.matcher(answer).find()) {
            confidence += 0.2f;
            reasonBuilder.append("包含引用标记; ");
        }
        
        // 检查是否明确表示无法回答
        if (answer.contains("无法找到") || answer.contains("没有相关") || answer.contains("不清楚")) {
            if (!StringUtils.hasText(context)) {
                confidence += 0.1f; // 没有上下文时明确表示无法回答是好的
                reasonBuilder.append("正确表示无相关信息; ");
            } else {
                confidence -= 0.1f; // 有上下文但表示无法回答可能有问题
                reasonBuilder.append("有上下文但表示无法回答; ");
            }
        }
        
        // 检查回答是否与问题相关（简单关键词匹配）
        if (hasKeywordOverlap(question, answer)) {
            confidence += 0.1f;
            reasonBuilder.append("与问题相关; ");
        }
        
        confidence = Math.max(0.0f, Math.min(1.0f, confidence)); // 限制在0-1范围内
        
        return AnswerQuality.builder()
                .isValid(confidence >= 0.3f)
                .confidence(confidence)
                .reason(reasonBuilder.toString())
                .hasReferences(CITATION_PATTERN.matcher(answer).find())
                .answerLength(answer.length())
                .build();
    }
    
    /**
     * 检查问题和回答是否有关键词重叠
     */
    private boolean hasKeywordOverlap(String question, String answer) {
        if (!StringUtils.hasText(question) || !StringUtils.hasText(answer)) {
            return false;
        }
        
        String[] questionWords = question.toLowerCase().split("\\s+");
        String answerLower = answer.toLowerCase();
        
        for (String word : questionWords) {
            if (word.length() > 2 && answerLower.contains(word)) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * 回答质量评估结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class AnswerQuality {
        private boolean isValid;
        private float confidence;
        private String reason;
        private boolean hasReferences;
        private int answerLength;
    }
}