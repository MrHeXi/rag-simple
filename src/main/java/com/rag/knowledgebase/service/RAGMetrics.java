package com.rag.knowledgebase.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * RAG系统性能监控和指标收集组件
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RAGMetrics {
    
    private final MeterRegistry meterRegistry;
    
    // 计数器
    private final Counter documentProcessedCounter;
    private final Counter documentFailedCounter;
    private final Counter questionAskedCounter;
    private final Counter answerGeneratedCounter;
    private final Counter vectorizationCounter;
    private final Counter retrievalCounter;
    private final Counter errorCounter;
    
    // 计时器
    private final Timer documentProcessingTimer;
    private final Timer vectorizationTimer;
    private final Timer retrievalTimer;
    private final Timer llmResponseTimer;
    private final Timer endToEndTimer;
    
    // 原子计数器（用于实时统计）
    private final AtomicLong activeDocumentProcessing = new AtomicLong(0);
    private final AtomicLong activeQuestions = new AtomicLong(0);
    private final AtomicLong totalDocuments = new AtomicLong(0);
    private final AtomicLong totalQuestions = new AtomicLong(0);
    
    public RAGMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        
        // 初始化计数器
        this.documentProcessedCounter = Counter.builder("rag.documents.processed")
                .description("Number of documents successfully processed")
                .register(meterRegistry);
                
        this.documentFailedCounter = Counter.builder("rag.documents.failed")
                .description("Number of documents failed to process")
                .register(meterRegistry);
                
        this.questionAskedCounter = Counter.builder("rag.questions.asked")
                .description("Number of questions asked")
                .register(meterRegistry);
                
        this.answerGeneratedCounter = Counter.builder("rag.answers.generated")
                .description("Number of answers generated")
                .register(meterRegistry);
                
        this.vectorizationCounter = Counter.builder("rag.vectorization.operations")
                .description("Number of vectorization operations")
                .register(meterRegistry);
                
        this.retrievalCounter = Counter.builder("rag.retrieval.operations")
                .description("Number of retrieval operations")
                .register(meterRegistry);
                
        this.errorCounter = Counter.builder("rag.errors.total")
                .description("Total number of errors")
                .tag("type", "unknown")
                .register(meterRegistry);
        
        // 初始化计时器
        this.documentProcessingTimer = Timer.builder("rag.documents.processing.time")
                .description("Time taken to process documents")
                .register(meterRegistry);
                
        this.vectorizationTimer = Timer.builder("rag.vectorization.time")
                .description("Time taken for vectorization")
                .register(meterRegistry);
                
        this.retrievalTimer = Timer.builder("rag.retrieval.time")
                .description("Time taken for retrieval")
                .register(meterRegistry);
                
        this.llmResponseTimer = Timer.builder("rag.llm.response.time")
                .description("Time taken for LLM response")
                .register(meterRegistry);
                
        this.endToEndTimer = Timer.builder("rag.question.end.to.end.time")
                .description("End-to-end time for question answering")
                .register(meterRegistry);
        
        // 注册原子计数器为Gauge
        meterRegistry.gauge("rag.documents.active.processing", activeDocumentProcessing);
        meterRegistry.gauge("rag.questions.active", activeQuestions);
        meterRegistry.gauge("rag.documents.total", totalDocuments);
        meterRegistry.gauge("rag.questions.total", totalQuestions);
    }
    
    // 文档处理指标
    public void recordDocumentProcessingTime(Duration duration) {
        documentProcessingTimer.record(duration);
        log.debug("Document processing time recorded: {}ms", duration.toMillis());
    }
    
    public void incrementDocumentProcessed() {
        documentProcessedCounter.increment();
        totalDocuments.incrementAndGet();
        log.debug("Document processed count incremented");
    }
    
    public void incrementDocumentFailed() {
        documentFailedCounter.increment();
        log.debug("Document failed count incremented");
    }
    
    public void incrementActiveDocumentProcessing() {
        activeDocumentProcessing.incrementAndGet();
        log.debug("Active document processing count: {}", activeDocumentProcessing.get());
    }
    
    public void decrementActiveDocumentProcessing() {
        activeDocumentProcessing.decrementAndGet();
        log.debug("Active document processing count: {}", activeDocumentProcessing.get());
    }
    
    // 向量化指标
    public void recordVectorizationTime(Duration duration) {
        vectorizationTimer.record(duration);
        vectorizationCounter.increment();
        log.debug("Vectorization time recorded: {}ms", duration.toMillis());
    }
    
    // 检索指标
    public void recordRetrievalLatency(Duration latency) {
        retrievalTimer.record(latency);
        retrievalCounter.increment();
        log.debug("Retrieval latency recorded: {}ms", latency.toMillis());
    }
    
    // 问答指标
    public void recordLLMResponseTime(Duration responseTime) {
        llmResponseTimer.record(responseTime);
        log.debug("LLM response time recorded: {}ms", responseTime.toMillis());
    }
    
    public void recordEndToEndQuestionTime(Duration duration) {
        endToEndTimer.record(duration);
        log.debug("End-to-end question time recorded: {}ms", duration.toMillis());
    }
    
    public void incrementQuestionAsked() {
        questionAskedCounter.increment();
        totalQuestions.incrementAndGet();
        activeQuestions.incrementAndGet();
        log.debug("Question asked count incremented");
    }
    
    public void incrementAnswerGenerated() {
        answerGeneratedCounter.increment();
        activeQuestions.decrementAndGet();
        log.debug("Answer generated count incremented");
    }
    
    // 错误指标
    public void incrementErrorCount(String errorType) {
        Counter.builder("rag.errors.total")
                .description("Total number of errors by type")
                .tag("type", errorType)
                .register(meterRegistry)
                .increment();
        log.warn("Error count incremented for type: {}", errorType);
    }
    
    public void incrementErrorCount(String errorType, String component) {
        Counter.builder("rag.errors.total")
                .description("Total number of errors by type and component")
                .tag("type", errorType)
                .tag("component", component)
                .register(meterRegistry)
                .increment();
        log.warn("Error count incremented for type: {}, component: {}", errorType, component);
    }
    
    // 获取统计信息
    public MetricsSnapshot getMetricsSnapshot() {
        return MetricsSnapshot.builder()
                .documentsProcessed(documentProcessedCounter.count())
                .documentsFailed(documentFailedCounter.count())
                .questionsAsked(questionAskedCounter.count())
                .answersGenerated(answerGeneratedCounter.count())
                .vectorizationOperations(vectorizationCounter.count())
                .retrievalOperations(retrievalCounter.count())
                .activeDocumentProcessing(activeDocumentProcessing.get())
                .activeQuestions(activeQuestions.get())
                .totalDocuments(totalDocuments.get())
                .totalQuestions(totalQuestions.get())
                .avgDocumentProcessingTime(documentProcessingTimer.mean(TimeUnit.MILLISECONDS))
                .avgVectorizationTime(vectorizationTimer.mean(TimeUnit.MILLISECONDS))
                .avgRetrievalTime(retrievalTimer.mean(TimeUnit.MILLISECONDS))
                .avgLLMResponseTime(llmResponseTimer.mean(TimeUnit.MILLISECONDS))
                .avgEndToEndTime(endToEndTimer.mean(TimeUnit.MILLISECONDS))
                .build();
    }
    
    // 记录自定义指标
    public void recordCustomMetric(String name, double value, String... tags) {
        meterRegistry.gauge(name, value);
        log.debug("Custom metric recorded: {} = {}", name, value);
    }
    
    // 记录自定义计时
    public Timer.Sample startTimer(String timerName) {
        Timer timer = Timer.builder(timerName)
                .register(meterRegistry);
        return Timer.start(meterRegistry);
    }
    
    public void stopTimer(Timer.Sample sample, String timerName) {
        Timer timer = Timer.builder(timerName)
                .register(meterRegistry);
        sample.stop(timer);
    }
    
    /**
     * 指标快照数据类
     */
    @lombok.Data
    @lombok.Builder
    public static class MetricsSnapshot {
        private double documentsProcessed;
        private double documentsFailed;
        private double questionsAsked;
        private double answersGenerated;
        private double vectorizationOperations;
        private double retrievalOperations;
        private long activeDocumentProcessing;
        private long activeQuestions;
        private long totalDocuments;
        private long totalQuestions;
        private double avgDocumentProcessingTime;
        private double avgVectorizationTime;
        private double avgRetrievalTime;
        private double avgLLMResponseTime;
        private double avgEndToEndTime;
    }
}