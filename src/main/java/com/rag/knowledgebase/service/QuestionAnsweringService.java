package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.LoggingConfiguration;
import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.Citation;
import com.rag.knowledgebase.model.RetrievalResult;
import com.rag.knowledgebase.model.enums.ErrorCode;
import com.rag.knowledgebase.service.ai.AIModelService;
import com.rag.knowledgebase.service.ai.AIServiceFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 问答引擎服务
 * 
 * 负责调用AI模型生成回答，实现上下文组装、提示词构建和流式回答生成。
 * 支持来源追踪和引用信息提取。
 * 集成性能监控和日志记录。
 * 
 * 支持多种AI服务提供商：
 * - Ollama (本地模型)
 * - OpenAI (GPT系列)
 * - Anthropic (Claude系列)
 * - 其他兼容提供商
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionAnsweringService {
    
    private final AIServiceFactory aiServiceFactory;
    private final RAGConfiguration ragConfiguration;
    private final CitationService citationService;
    private final RAGMetrics ragMetrics;
    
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

        long startTime = System.currentTimeMillis();
        ragMetrics.incrementQuestionAsked();
        
        log.info("开始生成回答，问题: {}", question);
        
        log.debug("开始生成回答，问题长度: {}, 上下文长度: {}", 
                question.length(), context != null ? context.length() : 0);
        
        try {
            // 构建提示词
            String prompt = buildPrompt(question, context);
            
            log.debug("构建的提示词长度: {}", prompt.length());
            
            // 获取当前配置的AI服务
            AIModelService aiService = aiServiceFactory.getAIService();
            
            // 调用AI模型生成流式回答
            return aiService.generateCompletion(prompt, ragConfiguration.getLlmModel())
                    .doOnNext(response -> log.trace("接收到回答片段: {}", response))
                    .doOnComplete(() -> {
                        // 记录成功指标
                        long duration = System.currentTimeMillis() - startTime;
                        ragMetrics.recordLLMResponseTime(Duration.ofMillis(duration));
                        ragMetrics.incrementAnswerGenerated();
                        
                        // 记录业务操作日志
                        LoggingConfiguration.logBusinessOperation("ANSWER_GENERATED", "SUCCESS",
                            "question", question.substring(0, Math.min(question.length(), 100)),
                            "contextLength", context != null ? context.length() : 0,
                            "duration", duration);
                        
                        // 记录性能日志
                        LoggingConfiguration.logPerformance("LLM_RESPONSE", duration,
                            "questionLength", question.length(),
                            "contextLength", context != null ? context.length() : 0,
                            "promptLength", prompt.length());
                        
                        log.debug("回答生成完成，耗时: {}ms", duration);
                    })
                    .onErrorMap(Exception.class, e -> {
                        // 记录失败指标
                        long duration = System.currentTimeMillis() - startTime;
                        ragMetrics.incrementErrorCount("LLM_GENERATION_FAILED", "QuestionAnsweringService");
                        
                        // 记录业务操作日志
                        LoggingConfiguration.logBusinessOperation("ANSWER_GENERATED", "FAILED",
                            "question", question.substring(0, Math.min(question.length(), 100)),
                            "error", e.getMessage(),
                            "duration", duration);
                        
                        if (e instanceof RAGException) {
                            return e;
                        }
                        log.error("回答生成过程中发生异常", e);
                        return new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                                String.format("回答生成失败: %s", e.getMessage()));
                    });
            
        } catch (Exception e) {
            // 记录失败指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.incrementErrorCount("PROMPT_BUILD_FAILED", "QuestionAnsweringService");
            
            // 记录业务操作日志
            LoggingConfiguration.logBusinessOperation("ANSWER_GENERATED", "FAILED",
                "question", question.substring(0, Math.min(question.length(), 100)),
                "error", e.getMessage(),
                "duration", duration);
            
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
        return citationService.extractCitations(answer, sources);
    }
    
    /**
     * 生成带引用标注的回答
     * 
     * @param question 用户问题
     * @param context 检索到的相关文档上下文
     * @param retrievalResults 检索结果（用于引用提取）
     * @return 包含回答和引用信息的结果
     */
    public AnswerWithCitations generateAnswerWithCitations(String question, String context, 
                                                          List<RetrievalResult> retrievalResults) {
        if (!StringUtils.hasText(question)) {
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, "问题不能为空");
        }
        
        log.debug("开始生成带引用的回答，问题长度: {}, 上下文长度: {}, 检索结果数量: {}", 
                question.length(), context != null ? context.length() : 0, 
                retrievalResults != null ? retrievalResults.size() : 0);
        
        try {
            // 构建增强的提示词（包含引用指导）
            String prompt = buildPromptWithCitationGuidance(question, context);
            
            // 获取当前配置的AI服务
            AIModelService aiService = aiServiceFactory.getAIService();
            
            // 生成回答
            StringBuilder answerBuilder = new StringBuilder();
            aiService.generateCompletion(prompt, ragConfiguration.getLlmModel())
                    .doOnNext(answerBuilder::append)
                    .blockLast(); // 等待完整回答
            
            String answer = answerBuilder.toString();
            
            // 提取引用信息
            List<Citation> citations = Collections.emptyList();
            if (retrievalResults != null && !retrievalResults.isEmpty()) {
                citations = extractCitations(answer, retrievalResults);
            }
            
            // 验证引用完整性
            CitationService.CitationValidationResult validation = 
                    citationService.validateCitations(citations);
            
            return AnswerWithCitations.builder()
                    .answer(answer)
                    .citations(citations)
                    .citationValidation(validation)
                    .retrievalResultsCount(retrievalResults != null ? retrievalResults.size() : 0)
                    .hasExplicitCitations(!citations.isEmpty() && 
                            citations.stream().anyMatch(c -> c.getAnswerStartPosition() != null))
                    .build();
            
        } catch (Exception e) {
            log.error("生成带引用的回答时发生异常", e);
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    String.format("回答生成失败: %s", e.getMessage()));
        }
    }
    
    /**
     * 格式化回答和引用信息
     * 
     * @param answerWithCitations 包含回答和引用的结果
     * @param format 格式类型（text, html, markdown）
     * @return 格式化的完整回答
     */
    public String formatAnswerWithCitations(AnswerWithCitations answerWithCitations, String format) {
        if (answerWithCitations == null || !StringUtils.hasText(answerWithCitations.getAnswer())) {
            return "";
        }
        
        StringBuilder formatted = new StringBuilder();
        formatted.append(answerWithCitations.getAnswer());
        
        if (answerWithCitations.getCitations() != null && !answerWithCitations.getCitations().isEmpty()) {
            formatted.append("\n\n");
            formatted.append(citationService.formatCitations(answerWithCitations.getCitations(), format));
        }
        
        return formatted.toString();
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
     * 构建包含引用指导的LLM提示词
     * 
     * @param question 用户问题
     * @param context 检索到的文档上下文
     * @return 构建好的提示词
     */
    private String buildPromptWithCitationGuidance(String question, String context) {
        StringBuilder promptBuilder = new StringBuilder();
        
        // 系统角色定义
        promptBuilder.append("你是一个专业的知识问答助手。请根据提供的文档内容回答用户的问题，并严格标注引用来源。\n\n");
        
        // 引用标注要求
        promptBuilder.append("引用标注要求：\n");
        promptBuilder.append("1. 当引用文档内容时，必须使用 [文档片段 X] 的格式标注来源，其中X是文档片段的编号\n");
        promptBuilder.append("2. 每个引用的文档片段都有明确的编号，请准确使用对应的编号\n");
        promptBuilder.append("3. 如果引用多个文档片段，请分别标注，如 [文档片段 1] 和 [文档片段 2]\n");
        promptBuilder.append("4. 引用标记应该紧跟在相关内容之后\n");
        promptBuilder.append("5. 即使是间接引用或总结，也要标注来源\n\n");
        
        // 回答质量要求
        promptBuilder.append("回答质量要求：\n");
        promptBuilder.append("1. 仅基于提供的文档内容进行回答，不要添加文档中没有的信息\n");
        promptBuilder.append("2. 如果文档中没有相关信息，请明确说明无法找到相关内容\n");
        promptBuilder.append("3. 回答要准确、简洁、有条理\n");
        promptBuilder.append("4. 优先使用相关性更高的文档片段内容\n");
        promptBuilder.append("5. 确保每个关键信息都有对应的引用标注\n\n");
        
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
        promptBuilder.append("请基于上述文档内容回答用户问题，并严格按照要求标注引用来源：\n");
        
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
     * 生成带完整引用处理的回答
     * 
     * @param question 用户问题
     * @param context 检索到的相关文档上下文
     * @param retrievalResults 检索结果（用于引用提取）
     * @return 包含回答和完整引用处理的结果
     */
    public AnswerWithCitationHandling generateAnswerWithCitationHandling(String question, String context, 
                                                                        List<RetrievalResult> retrievalResults) {
        if (!StringUtils.hasText(question)) {
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, "问题不能为空");
        }
        
        log.debug("开始生成带完整引用处理的回答，问题长度: {}, 上下文长度: {}, 检索结果数量: {}", 
                question.length(), context != null ? context.length() : 0, 
                retrievalResults != null ? retrievalResults.size() : 0);
        
        long startTime = System.currentTimeMillis();
        
        try {
            // 构建增强的提示词（包含引用指导）
            String prompt = buildPromptWithCitationGuidance(question, context);
            
            // 获取当前配置的AI服务
            AIModelService aiService = aiServiceFactory.getAIService();
            
            // 生成回答
            StringBuilder answerBuilder = new StringBuilder();
            aiService.generateCompletion(prompt, ragConfiguration.getLlmModel())
                    .doOnNext(answerBuilder::append)
                    .blockLast(); // 等待完整回答
            
            String answer = answerBuilder.toString();
            
            // 处理缺失引用信息的情况
            CitationService.AnswerWithCitationHandling citationHandling = 
                    citationService.handleMissingCitations(answer, retrievalResults != null ? retrievalResults : Collections.emptyList());
            
            // 进行详细的引用验证
            CitationService.DetailedCitationValidation detailedValidation = 
                    citationService.validateCitationIntegrity(answer, citationHandling.getCitations(), retrievalResults);
            
            long processingTime = System.currentTimeMillis() - startTime;
            
            return AnswerWithCitationHandling.builder()
                    .originalAnswer(answer)
                    .processedAnswer(citationHandling.getProcessedAnswer())
                    .citations(citationHandling.getCitations())
                    .hasUntraceableContent(citationHandling.isHasUntraceableContent())
                    .untraceableSegments(citationHandling.getUntraceableSegments())
                    .citationCoverage(citationHandling.getCitationCoverage())
                    .coverageAnalysis(citationHandling.getCoverageAnalysis())
                    .detailedValidation(detailedValidation)
                    .retrievalResultsCount(retrievalResults != null ? retrievalResults.size() : 0)
                    .generatedAt(LocalDateTime.now())
                    .processingTimeMs(processingTime)
                    .build();
            
        } catch (Exception e) {
            log.error("生成带完整引用处理的回答时发生异常", e);
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, 
                    String.format("回答生成失败: %s", e.getMessage()));
        }
    }
    
    /**
     * 验证和修复引用信息
     * 
     * @param answer 原始回答
     * @param retrievalResults 检索结果
     * @return 修复后的引用处理结果
     */
    public CitationRepairResult repairCitationIssues(String answer, List<RetrievalResult> retrievalResults) {
        if (!StringUtils.hasText(answer)) {
            return CitationRepairResult.builder()
                    .success(false)
                    .errorMessage("回答内容为空")
                    .build();
        }
        
        try {
            // 1. 分析当前引用状态
            List<Citation> originalCitations = citationService.extractCitations(answer, retrievalResults);
            CitationService.DetailedCitationValidation originalValidation = 
                    citationService.validateCitationIntegrity(answer, originalCitations, retrievalResults);
            
            // 2. 处理缺失引用
            CitationService.AnswerWithCitationHandling handlingResult = 
                    citationService.handleMissingCitations(answer, retrievalResults);
            
            // 3. 计算修复效果
            CitationService.DetailedCitationValidation repairedValidation = 
                    citationService.validateCitationIntegrity(
                            handlingResult.getProcessedAnswer(), 
                            handlingResult.getCitations(), 
                            retrievalResults);
            
            List<String> repairActions = new ArrayList<>();
            
            if (handlingResult.isHasUntraceableContent()) {
                repairActions.add("标注了 " + handlingResult.getUntraceableSegments().size() + " 个无法溯源的内容段");
            }
            
            if (handlingResult.getCitations().size() > originalCitations.size()) {
                repairActions.add("添加了 " + (handlingResult.getCitations().size() - originalCitations.size()) + " 个占位符引用");
            }
            
            if (repairedValidation.getQualityScore() > originalValidation.getQualityScore()) {
                repairActions.add("提升了引用质量评分从 " + 
                        String.format("%.2f", originalValidation.getQualityScore()) + " 到 " + 
                        String.format("%.2f", repairedValidation.getQualityScore()));
            }
            
            return CitationRepairResult.builder()
                    .success(true)
                    .originalAnswer(answer)
                    .repairedAnswer(handlingResult.getProcessedAnswer())
                    .originalCitations(originalCitations)
                    .repairedCitations(handlingResult.getCitations())
                    .originalValidation(originalValidation)
                    .repairedValidation(repairedValidation)
                    .repairActions(repairActions)
                    .improvementScore(repairedValidation.getQualityScore() - originalValidation.getQualityScore())
                    .build();
            
        } catch (Exception e) {
            log.error("修复引用信息时发生异常", e);
            return CitationRepairResult.builder()
                    .success(false)
                    .errorMessage("修复过程中发生异常: " + e.getMessage())
                    .build();
        }
    }
    
    /**
     * 格式化带引用处理的完整回答
     * 
     * @param result 引用处理结果
     * @param format 格式类型（text, html, markdown）
     * @param includeMetadata 是否包含元数据信息
     * @return 格式化的完整回答
     */
    public String formatAnswerWithCitationHandling(AnswerWithCitationHandling result, String format, boolean includeMetadata) {
        if (result == null || !StringUtils.hasText(result.getProcessedAnswer())) {
            return "";
        }
        
        StringBuilder formatted = new StringBuilder();
        
        // 主要回答内容
        formatted.append(result.getProcessedAnswer());
        
        // 引用信息
        if (result.getCitations() != null && !result.getCitations().isEmpty()) {
            formatted.append("\n\n");
            formatted.append(citationService.formatCitations(result.getCitations(), format));
        }
        
        // 元数据信息（如果需要）
        if (includeMetadata) {
            formatted.append("\n\n");
            
            switch (format.toLowerCase()) {
                case "html":
                    formatted.append("<div class=\"citation-metadata\">");
                    formatted.append("<h5>引用质量信息</h5>");
                    formatted.append("<p>引用覆盖率: ").append(String.format("%.1f%%", result.getCitationCoverage() * 100)).append("</p>");
                    if (result.isHasUntraceableContent()) {
                        formatted.append("<p class=\"warning\">包含 ").append(result.getUntraceableSegments().size()).append(" 个无法溯源的内容段</p>");
                    }
                    if (result.getDetailedValidation() != null) {
                        formatted.append("<p>质量评分: ").append(String.format("%.2f", result.getDetailedValidation().getQualityScore())).append("</p>");
                    }
                    formatted.append("</div>");
                    break;
                    
                case "markdown":
                    formatted.append("### 引用质量信息\n\n");
                    formatted.append("- 引用覆盖率: ").append(String.format("%.1f%%", result.getCitationCoverage() * 100)).append("\n");
                    if (result.isHasUntraceableContent()) {
                        formatted.append("- ⚠️ 包含 ").append(result.getUntraceableSegments().size()).append(" 个无法溯源的内容段\n");
                    }
                    if (result.getDetailedValidation() != null) {
                        formatted.append("- 质量评分: ").append(String.format("%.2f", result.getDetailedValidation().getQualityScore())).append("\n");
                    }
                    break;
                    
                default: // text
                    formatted.append("--- 引用质量信息 ---\n");
                    formatted.append("引用覆盖率: ").append(String.format("%.1f%%", result.getCitationCoverage() * 100)).append("\n");
                    if (result.isHasUntraceableContent()) {
                        formatted.append("警告: 包含 ").append(result.getUntraceableSegments().size()).append(" 个无法溯源的内容段\n");
                    }
                    if (result.getDetailedValidation() != null) {
                        formatted.append("质量评分: ").append(String.format("%.2f", result.getDetailedValidation().getQualityScore())).append("\n");
                    }
                    break;
            }
        }
        
        return formatted.toString();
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
    
    /**
     * 包含回答和引用信息的结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class AnswerWithCitations {
        private String answer;
        private List<Citation> citations;
        private CitationService.CitationValidationResult citationValidation;
        private int retrievalResultsCount;
        private boolean hasExplicitCitations;
        private LocalDateTime generatedAt;
        private long processingTimeMs;
    }
    
    /**
     * 带完整引用处理的回答结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class AnswerWithCitationHandling {
        private String originalAnswer;
        private String processedAnswer;
        private List<Citation> citations;
        private boolean hasUntraceableContent;
        private List<String> untraceableSegments;
        private float citationCoverage;
        private CitationService.CitationCoverageAnalysis coverageAnalysis;
        private CitationService.DetailedCitationValidation detailedValidation;
        private int retrievalResultsCount;
        private LocalDateTime generatedAt;
        private long processingTimeMs;
    }
    
    /**
     * 引用修复结果
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class CitationRepairResult {
        private boolean success;
        private String errorMessage;
        private String originalAnswer;
        private String repairedAnswer;
        private List<Citation> originalCitations;
        private List<Citation> repairedCitations;
        private CitationService.DetailedCitationValidation originalValidation;
        private CitationService.DetailedCitationValidation repairedValidation;
        private List<String> repairActions;
        private float improvementScore;
    }
}