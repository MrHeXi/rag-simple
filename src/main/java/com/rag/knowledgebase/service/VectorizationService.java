package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.LoggingConfiguration;
import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.VectorRecord;
import com.rag.knowledgebase.model.enums.ProcessingStatus;
import com.rag.knowledgebase.service.ai.AIModelService;
import com.rag.knowledgebase.service.ai.AIServiceFactory;
import com.rag.knowledgebase.service.vector.VectorStore;
import com.rag.knowledgebase.service.vector.VectorStoreException;
import com.rag.knowledgebase.service.vector.VectorStoreFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 向量化服务
 * 
 * 负责将文档片段转换为向量并存储到向量数据库中。
 * 整合文档切片、向量生成和存储流程，支持批量处理和状态管理。
 * 集成性能监控和日志记录。
 * 
 * 支持多种AI服务提供商的嵌入模型：
 * - Ollama (本地嵌入模型)
 * - OpenAI (text-embedding系列)
 * - 其他兼容提供商
 */
@Slf4j
@Service
public class VectorizationService {
    
    private final AIServiceFactory aiServiceFactory;
    private final VectorStoreFactory vectorStoreFactory;
    private final RAGConfiguration ragConfiguration;
    private final RAGMetrics ragMetrics;
    
    // 向量化任务状态管理
    private final Map<String, VectorizationTaskStatus> taskStatusMap = new ConcurrentHashMap<>();
    private final AtomicInteger taskCounter = new AtomicInteger(0);
    
    /**
     * 向量化任务状态
     */
    public static class VectorizationTaskStatus {
        private final String taskId;
        private final String documentId;
        private final int totalChunks;
        private final AtomicInteger processedChunks = new AtomicInteger(0);
        private final AtomicInteger successfulChunks = new AtomicInteger(0);
        private final AtomicInteger failedChunks = new AtomicInteger(0);
        private ProcessingStatus status = ProcessingStatus.UPLOADED;
        private final long startTime = System.currentTimeMillis();
        private long endTime = 0;
        private String errorMessage;
        
        public VectorizationTaskStatus(String taskId, String documentId, int totalChunks) {
            this.taskId = taskId;
            this.documentId = documentId;
            this.totalChunks = totalChunks;
        }
        
        // Getters
        public String getTaskId() { return taskId; }
        public String getDocumentId() { return documentId; }
        public int getTotalChunks() { return totalChunks; }
        public int getProcessedChunks() { return processedChunks.get(); }
        public int getSuccessfulChunks() { return successfulChunks.get(); }
        public int getFailedChunks() { return failedChunks.get(); }
        public ProcessingStatus getStatus() { return status; }
        public long getStartTime() { return startTime; }
        public long getEndTime() { return endTime; }
        public String getErrorMessage() { return errorMessage; }
        
        public double getProgress() {
            return totalChunks > 0 ? (double) processedChunks.get() / totalChunks : 0.0;
        }
        
        public long getDuration() {
            return endTime > 0 ? endTime - startTime : System.currentTimeMillis() - startTime;
        }
        
        // Status update methods
        public void setStatus(ProcessingStatus status) { this.status = status; }
        public void setEndTime(long endTime) { this.endTime = endTime; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        public void incrementProcessed() { processedChunks.incrementAndGet(); }
        public void incrementSuccessful() { successfulChunks.incrementAndGet(); }
        public void incrementFailed() { failedChunks.incrementAndGet(); }
    }
    
    @Autowired
    public VectorizationService(AIServiceFactory aiServiceFactory,
                               VectorStoreFactory vectorStoreFactory,
                               RAGConfiguration ragConfiguration,
                               RAGMetrics ragMetrics) {
        this.aiServiceFactory = aiServiceFactory;
        this.vectorStoreFactory = vectorStoreFactory;
        this.ragConfiguration = ragConfiguration;
        this.ragMetrics = ragMetrics;
    }
    
    /**
     * 向量化单个文档片段并存储
     * 
     * @param documentChunk 文档片段
     * @return 生成的向量记录
     * @throws VectorStoreException 向量化或存储失败时抛出异常
     */
    public VectorRecord vectorizeAndStore(DocumentChunk documentChunk) {
        try {
            log.debug("Vectorizing document chunk: {}", documentChunk.getId());
            
            // 生成向量
            List<Float> vector = generateEmbedding(documentChunk.getContent());
            
            // 创建向量记录
            VectorRecord vectorRecord = createVectorRecord(documentChunk, vector);
            
            // 存储到向量数据库
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            vectorStore.store(vectorRecord);
            
            log.debug("Successfully vectorized and stored chunk: {}", documentChunk.getId());
            return vectorRecord;
            
        } catch (Exception e) {
            log.error("Failed to vectorize and store document chunk: {}", documentChunk.getId(), e);
            throw new VectorStoreException("Failed to vectorize and store document chunk", e);
        }
    }
    
    /**
     * 批量向量化文档片段并存储（带状态管理）
     * 
     * @param documentChunks 文档片段列表
     * @return 向量化任务状态
     * @throws VectorStoreException 向量化或存储失败时抛出异常
     */
    public VectorizationTaskStatus vectorizeAndStoreBatchWithStatus(List<DocumentChunk> documentChunks) {
        if (documentChunks == null || documentChunks.isEmpty()) {
            throw new IllegalArgumentException("Document chunks cannot be null or empty");
        }
        
        // 创建任务状态
        String taskId = "vectorization-task-" + taskCounter.incrementAndGet();
        String documentId = documentChunks.get(0).getDocumentId();
        VectorizationTaskStatus taskStatus = new VectorizationTaskStatus(taskId, documentId, documentChunks.size());
        taskStatusMap.put(taskId, taskStatus);
        
        try {
            log.info("Starting vectorization task {} for document {} with {} chunks", 
                    taskId, documentId, documentChunks.size());
            
            taskStatus.setStatus(ProcessingStatus.VECTORIZING);
            
            List<VectorRecord> vectorRecords = new ArrayList<>();
            
            // 批量生成向量
            for (DocumentChunk chunk : documentChunks) {
                try {
                    List<Float> vector = generateEmbedding(chunk.getContent());
                    VectorRecord vectorRecord = createVectorRecord(chunk, vector);
                    vectorRecords.add(vectorRecord);
                    
                    taskStatus.incrementProcessed();
                    taskStatus.incrementSuccessful();
                    
                } catch (Exception e) {
                    log.error("Failed to vectorize chunk {} in task {}, skipping", chunk.getId(), taskId, e);
                    taskStatus.incrementProcessed();
                    taskStatus.incrementFailed();
                    // 继续处理其他片段，不因单个失败而中断整个批次
                }
            }
            
            if (vectorRecords.isEmpty()) {
                log.warn("No vectors generated from {} chunks in task {}", documentChunks.size(), taskId);
                taskStatus.setStatus(ProcessingStatus.FAILED);
                taskStatus.setErrorMessage("No vectors could be generated from any chunks");
                taskStatus.setEndTime(System.currentTimeMillis());
                return taskStatus;
            }
            
            // 批量存储到向量数据库
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            vectorStore.storeBatch(vectorRecords);
            
            taskStatus.setStatus(ProcessingStatus.COMPLETED);
            taskStatus.setEndTime(System.currentTimeMillis());
            
            log.info("Successfully completed vectorization task {} - processed {} chunks, {} successful, {} failed", 
                    taskId, taskStatus.getProcessedChunks(), taskStatus.getSuccessfulChunks(), taskStatus.getFailedChunks());
            
            return taskStatus;
            
        } catch (Exception e) {
            log.error("Failed to complete vectorization task {}", taskId, e);
            taskStatus.setStatus(ProcessingStatus.FAILED);
            taskStatus.setErrorMessage(e.getMessage());
            taskStatus.setEndTime(System.currentTimeMillis());
            throw new VectorStoreException("Failed to complete vectorization task: " + taskId, e);
        }
    }
    
    /**
     * 批量向量化文档片段并存储
     * 
     * @param documentChunks 文档片段列表
     * @return 生成的向量记录列表
     * @throws VectorStoreException 向量化或存储失败时抛出异常
     */
    public List<VectorRecord> vectorizeAndStoreBatch(List<DocumentChunk> documentChunks) {
        if (documentChunks == null || documentChunks.isEmpty()) {
            return Collections.emptyList();
        }
        
        try {
            log.info("Starting batch vectorization for {} document chunks", documentChunks.size());
            
            List<VectorRecord> vectorRecords = new ArrayList<>();
            
            // 批量生成向量
            for (DocumentChunk chunk : documentChunks) {
                try {
                    List<Float> vector = generateEmbedding(chunk.getContent());
                    VectorRecord vectorRecord = createVectorRecord(chunk, vector);
                    vectorRecords.add(vectorRecord);
                    
                } catch (Exception e) {
                    log.error("Failed to vectorize chunk {}, skipping", chunk.getId(), e);
                    // 继续处理其他片段，不因单个失败而中断整个批次
                }
            }
            
            if (vectorRecords.isEmpty()) {
                log.warn("No vectors generated from {} chunks", documentChunks.size());
                return Collections.emptyList();
            }
            
            // 批量存储到向量数据库
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            vectorStore.storeBatch(vectorRecords);
            
            log.info("Successfully vectorized and stored {} out of {} document chunks", 
                    vectorRecords.size(), documentChunks.size());
            
            return vectorRecords;
            
        } catch (Exception e) {
            log.error("Failed to vectorize and store document chunks in batch", e);
            throw new VectorStoreException("Failed to vectorize and store document chunks in batch", e);
        }
    }
    
    /**
     * 搜索相似的文档片段
     * 
     * @param query 查询文本
     * @param topK 返回最相似的K个结果
     * @return 相似的向量记录列表
     * @throws VectorStoreException 搜索失败时抛出异常
     */
    public List<VectorRecord> searchSimilarChunks(String query, int topK) {
        try {
            log.debug("Searching for similar chunks with query: {}", query);
            
            // 将查询文本向量化
            List<Float> queryVector = generateEmbedding(query);
            
            // 执行相似度搜索
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            List<VectorRecord> results = vectorStore.similaritySearch(
                queryVector, 
                topK, 
                ragConfiguration.getSimilarityThreshold()
            );
            
            log.debug("Found {} similar chunks for query", results.size());
            return results;
            
        } catch (Exception e) {
            log.error("Failed to search similar chunks for query: {}", query, e);
            throw new VectorStoreException("Failed to search similar chunks", e);
        }
    }
    
    /**
     * 删除指定文档的所有向量记录
     * 
     * @param documentId 文档ID
     * @return 删除的记录数量
     */
    public int deleteVectorsByDocumentId(String documentId) {
        try {
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            int deletedCount = vectorStore.deleteByDocumentId(documentId);
            
            log.info("Deleted {} vector records for document: {}", deletedCount, documentId);
            return deletedCount;
            
        } catch (Exception e) {
            log.error("Failed to delete vectors for document: {}", documentId, e);
            throw new VectorStoreException("Failed to delete vectors for document", e);
        }
    }
    
    /**
     * 获取向量存储统计信息
     * 
     * @return 统计信息映射
     */
    public Map<String, Object> getVectorStoreStats() {
        try {
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            
            Map<String, Object> stats = new HashMap<>();
            stats.put("storage_type", vectorStore.getStorageType());
            stats.put("total_vectors", vectorStore.count());
            stats.put("is_healthy", vectorStore.isHealthy());
            stats.put("similarity_threshold", ragConfiguration.getSimilarityThreshold());
            stats.put("embedding_model", ragConfiguration.getEmbeddingModel());
            
            return stats;
            
        } catch (Exception e) {
            log.error("Failed to get vector store statistics", e);
            throw new VectorStoreException("Failed to get vector store statistics", e);
        }
    }
    
    /**
     * 检查向量存储是否健康
     * 
     * @return 是否健康
     */
    public boolean isVectorStoreHealthy() {
        try {
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            return vectorStore.isHealthy();
        } catch (Exception e) {
            log.warn("Vector store health check failed", e);
            return false;
        }
    }
    
    /**
     * 获取向量化任务状态
     * 
     * @param taskId 任务ID
     * @return 任务状态，如果不存在则返回null
     */
    public VectorizationTaskStatus getTaskStatus(String taskId) {
        return taskStatusMap.get(taskId);
    }
    
    /**
     * 获取所有向量化任务状态
     * 
     * @return 所有任务状态列表
     */
    public List<VectorizationTaskStatus> getAllTaskStatuses() {
        return new ArrayList<>(taskStatusMap.values());
    }
    
    /**
     * 获取指定文档的向量化任务状态
     * 
     * @param documentId 文档ID
     * @return 该文档的任务状态列表
     */
    public List<VectorizationTaskStatus> getTaskStatusesByDocumentId(String documentId) {
        return taskStatusMap.values().stream()
                .filter(status -> documentId.equals(status.getDocumentId()))
                .collect(Collectors.toList());
    }
    
    /**
     * 清理已完成的任务状态（保留最近100个）
     */
    public void cleanupCompletedTasks() {
        List<VectorizationTaskStatus> completedTasks = taskStatusMap.values().stream()
                .filter(status -> status.getStatus() == ProcessingStatus.COMPLETED || 
                                status.getStatus() == ProcessingStatus.FAILED)
                .sorted((a, b) -> Long.compare(b.getEndTime(), a.getEndTime()))
                .collect(Collectors.toList());
        
        if (completedTasks.size() > 100) {
            List<VectorizationTaskStatus> tasksToRemove = completedTasks.subList(100, completedTasks.size());
            for (VectorizationTaskStatus task : tasksToRemove) {
                taskStatusMap.remove(task.getTaskId());
            }
            log.info("Cleaned up {} completed vectorization tasks", tasksToRemove.size());
        }
    }
    
    /**
     * 获取向量化服务统计信息
     * 
     * @return 统计信息
     */
    public Map<String, Object> getVectorizationStats() {
        Map<String, Object> stats = getVectorStoreStats();
        
        // 添加任务统计
        long totalTasks = taskStatusMap.size();
        long completedTasks = taskStatusMap.values().stream()
                .mapToLong(status -> status.getStatus() == ProcessingStatus.COMPLETED ? 1 : 0)
                .sum();
        long failedTasks = taskStatusMap.values().stream()
                .mapToLong(status -> status.getStatus() == ProcessingStatus.FAILED ? 1 : 0)
                .sum();
        long processingTasks = taskStatusMap.values().stream()
                .mapToLong(status -> status.getStatus() == ProcessingStatus.VECTORIZING ? 1 : 0)
                .sum();
        
        stats.put("total_tasks", totalTasks);
        stats.put("completed_tasks", completedTasks);
        stats.put("failed_tasks", failedTasks);
        stats.put("processing_tasks", processingTasks);
        
        return stats;
    }
    
    /**
     * 生成文本的嵌入向量
     */
    private List<Float> generateEmbedding(String text) {
        long startTime = System.currentTimeMillis();
        
        try {
            // 获取当前配置的AI服务
            AIModelService aiService = aiServiceFactory.getAIService();
            List<Float> embedding = aiService.generateEmbedding(text, ragConfiguration.getEmbeddingModel());
            
            // 记录向量化指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.recordVectorizationTime(Duration.ofMillis(duration));
            
            // 记录性能日志
            LoggingConfiguration.logPerformance("VECTORIZATION", duration,
                "textLength", text.length(),
                "vectorDimension", embedding.size());
            
            return embedding;
            
        } catch (Exception e) {
            // 记录失败指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.incrementErrorCount("VECTORIZATION_FAILED", "VectorizationService");
            
            // 记录业务操作日志
            LoggingConfiguration.logBusinessOperation("VECTORIZATION", "FAILED",
                "textLength", text.length(),
                "error", e.getMessage(),
                "duration", duration);
            
            throw e;
        }
    }
    
    /**
     * 创建向量记录
     */
    private VectorRecord createVectorRecord(DocumentChunk documentChunk, List<Float> vector) {
        Map<String, String> metadata = new HashMap<>();
        metadata.put("document_id", documentChunk.getDocumentId());
        metadata.put("chunk_index", String.valueOf(documentChunk.getChunkIndex()));
        metadata.put("start_position", String.valueOf(documentChunk.getStartPosition()));
        metadata.put("end_position", String.valueOf(documentChunk.getEndPosition()));
        
        // 添加文档片段的元数据
        if (documentChunk.getMetadata() != null) {
            documentChunk.getMetadata().forEach((key, value) -> 
                metadata.put(key, String.valueOf(value)));
        }
        
        return VectorRecord.builder()
            .id(UUID.randomUUID().toString())
            .chunkId(documentChunk.getId())
            .vector(vector)
            .content(documentChunk.getContent())
            .metadata(metadata)
            .dimension(vector.size())
            .timestamp(System.currentTimeMillis())
            .build();
    }
}