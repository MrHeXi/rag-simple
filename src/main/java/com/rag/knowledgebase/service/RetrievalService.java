package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.LoggingConfiguration;
import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.mapper.DocumentChunkMapper;
import com.rag.knowledgebase.mapper.DocumentMetadataMapper;
import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.RetrievalResult;
import com.rag.knowledgebase.model.VectorRecord;
import com.rag.knowledgebase.service.vector.VectorStore;
import com.rag.knowledgebase.service.vector.VectorStoreException;
import com.rag.knowledgebase.service.vector.VectorStoreFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 检索服务
 * 
 * 负责根据用户问题检索相关文档片段，实现问题向量化、相似度搜索、
 * 结果排序和过滤等核心检索功能。
 * 集成性能监控和日志记录。
 */
@Slf4j
@Service
public class RetrievalService {
    
    private final OllamaService ollamaService;
    private final VectorStoreFactory vectorStoreFactory;
    private final DocumentChunkMapper documentChunkMapper;
    private final DocumentMetadataMapper documentMetadataMapper;
    private final RAGConfiguration ragConfiguration;
    private final RAGMetrics ragMetrics;
    
    @Autowired
    public RetrievalService(OllamaService ollamaService,
                           VectorStoreFactory vectorStoreFactory,
                           DocumentChunkMapper documentChunkMapper,
                           DocumentMetadataMapper documentMetadataMapper,
                           RAGConfiguration ragConfiguration,
                           RAGMetrics ragMetrics) {
        this.ollamaService = ollamaService;
        this.vectorStoreFactory = vectorStoreFactory;
        this.documentChunkMapper = documentChunkMapper;
        this.documentMetadataMapper = documentMetadataMapper;
        this.ragConfiguration = ragConfiguration;
        this.ragMetrics = ragMetrics;
    }
    
    /**
     * 检索与问题相关的文档片段
     * 
     * @param query 用户问题
     * @param maxResults 最大返回结果数量
     * @return 按相关性排序的检索结果列表
     * @throws VectorStoreException 检索失败时抛出异常
     */
    public List<RetrievalResult> retrieveRelevantChunks(String query, int maxResults) {
        if (!StringUtils.hasText(query)) {
            log.warn("Query is empty or null, returning empty results");
            return Collections.emptyList();
        }
        
        if (maxResults <= 0) {
            maxResults = ragConfiguration.getMaxRetrievalResults();
        }
        
        long startTime = System.currentTimeMillis();
        
        try {
            log.debug("Retrieving relevant chunks for query: {} (max results: {})", query, maxResults);
            
            // 1. 问题向量化
            List<Float> queryVector = vectorizeQuery(query);
            
            // 2. 执行向量相似度搜索
            List<VectorRecord> vectorResults = performVectorSearch(queryVector, maxResults);
            
            if (vectorResults.isEmpty()) {
                log.info("No similar vectors found for query: {}", query);
                return Collections.emptyList();
            }
            
            // 3. 构建检索结果
            List<RetrievalResult> retrievalResults = buildRetrievalResults(vectorResults, query);
            
            // 4. 排序和过滤结果
            List<RetrievalResult> filteredResults = sortAndFilterResults(retrievalResults, maxResults);
            
            // 记录成功指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.recordRetrievalLatency(Duration.ofMillis(duration));
            
            // 记录业务操作日志
            LoggingConfiguration.logBusinessOperation("RETRIEVAL", "SUCCESS",
                "query", query.substring(0, Math.min(query.length(), 100)),
                "maxResults", maxResults,
                "foundResults", filteredResults.size(),
                "candidateResults", vectorResults.size(),
                "duration", duration);
            
            // 记录性能日志
            LoggingConfiguration.logPerformance("RETRIEVAL", duration,
                "queryLength", query.length(),
                "maxResults", maxResults,
                "foundResults", filteredResults.size(),
                "candidateResults", vectorResults.size());
            
            log.info("Retrieved {} relevant chunks for query (filtered from {} candidates)", 
                    filteredResults.size(), vectorResults.size());
            
            return filteredResults;
            
        } catch (Exception e) {
            // 记录失败指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.incrementErrorCount("RETRIEVAL_FAILED", "RetrievalService");
            
            // 记录业务操作日志
            LoggingConfiguration.logBusinessOperation("RETRIEVAL", "FAILED",
                "query", query.substring(0, Math.min(query.length(), 100)),
                "error", e.getMessage(),
                "duration", duration);
            
            log.error("Failed to retrieve relevant chunks for query: {}", query, e);
            throw new VectorStoreException("Failed to retrieve relevant chunks", e);
        }
    }
    
    /**
     * 检索与问题相关的文档片段（使用默认最大结果数量）
     * 
     * @param query 用户问题
     * @return 按相关性排序的检索结果列表
     */
    public List<RetrievalResult> retrieveRelevantChunks(String query) {
        return retrieveRelevantChunks(query, ragConfiguration.getMaxRetrievalResults());
    }
    
    /**
     * 构建用于LLM的上下文字符串
     * 
     * @param retrievalResults 检索结果列表
     * @return 格式化的上下文字符串
     */
    public String buildContext(List<RetrievalResult> retrievalResults) {
        if (retrievalResults == null || retrievalResults.isEmpty()) {
            return "";
        }
        
        StringBuilder contextBuilder = new StringBuilder();
        
        for (int i = 0; i < retrievalResults.size(); i++) {
            RetrievalResult result = retrievalResults.get(i);
            DocumentChunk chunk = result.getChunk();
            DocumentMetadata metadata = result.getDocumentMetadata();
            
            contextBuilder.append("【文档片段 ").append(i + 1).append("】\n");
            
            if (metadata != null && StringUtils.hasText(metadata.getFilename())) {
                contextBuilder.append("来源: ").append(metadata.getFilename()).append("\n");
            }
            
            if (StringUtils.hasText(chunk.getTitle())) {
                contextBuilder.append("标题: ").append(chunk.getTitle()).append("\n");
            }
            
            contextBuilder.append("内容: ").append(chunk.getContent()).append("\n");
            contextBuilder.append("相关性评分: ").append(String.format("%.3f", result.getScore())).append("\n");
            contextBuilder.append("\n");
        }
        
        return contextBuilder.toString();
    }
    
    /**
     * 根据文档ID检索相关片段
     * 
     * @param documentId 文档ID
     * @param query 查询文本（可选，用于相关性排序）
     * @param maxResults 最大返回结果数量
     * @return 文档片段列表
     */
    public List<RetrievalResult> retrieveChunksByDocumentId(String documentId, String query, int maxResults) {
        if (!StringUtils.hasText(documentId)) {
            return Collections.emptyList();
        }
        
        try {
            log.debug("Retrieving chunks for document: {} (max results: {})", documentId, maxResults);
            
            // 获取文档元数据
            DocumentMetadata documentMetadata = documentMetadataMapper.findById(documentId);
            if (documentMetadata == null) {
                log.warn("Document metadata not found for ID: {}", documentId);
                return Collections.emptyList();
            }
            
            // 获取文档片段
            List<DocumentChunk> chunks = documentChunkMapper.findByDocumentId(documentId);
            if (chunks.isEmpty()) {
                log.warn("No chunks found for document: {}", documentId);
                return Collections.emptyList();
            }
            
            // 构建检索结果
            List<RetrievalResult> results = chunks.stream()
                    .limit(maxResults > 0 ? maxResults : chunks.size())
                    .map(chunk -> RetrievalResult.builder()
                            .chunk(chunk)
                            .documentMetadata(documentMetadata)
                            .score(1.0f) // 默认评分
                            .rank(chunk.getChunkIndex())
                            .aboveThreshold(true)
                            .retrievalMetadata(Map.of("retrieval_type", "document_based"))
                            .build())
                    .collect(Collectors.toList());
            
            // 如果提供了查询文本，则进行相关性排序
            if (StringUtils.hasText(query)) {
                results = rankByRelevance(results, query);
            }
            
            log.info("Retrieved {} chunks for document: {}", results.size(), documentId);
            return results;
            
        } catch (Exception e) {
            log.error("Failed to retrieve chunks for document: {}", documentId, e);
            throw new VectorStoreException("Failed to retrieve chunks for document", e);
        }
    }
    
    /**
     * 获取检索统计信息
     * 
     * @return 统计信息映射
     */
    public Map<String, Object> getRetrievalStats() {
        Map<String, Object> stats = new HashMap<>();
        
        try {
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            
            stats.put("vector_store_type", vectorStore.getStorageType());
            stats.put("total_vectors", vectorStore.count());
            stats.put("vector_store_healthy", vectorStore.isHealthy());
            stats.put("similarity_threshold", ragConfiguration.getSimilarityThreshold());
            stats.put("max_retrieval_results", ragConfiguration.getMaxRetrievalResults());
            stats.put("embedding_model", ragConfiguration.getEmbeddingModel());
            
            // 文档统计
            long totalDocuments = documentMetadataMapper.countAll();
            long totalChunks = documentChunkMapper.countAll();
            
            stats.put("total_documents", totalDocuments);
            stats.put("total_chunks", totalChunks);
            stats.put("avg_chunks_per_document", totalDocuments > 0 ? (double) totalChunks / totalDocuments : 0.0);
            
        } catch (Exception e) {
            log.error("Failed to get retrieval statistics", e);
            stats.put("error", "Failed to get statistics: " + e.getMessage());
        }
        
        return stats;
    }
    
    /**
     * 检查检索服务是否健康
     * 
     * @return 是否健康
     */
    public boolean isHealthy() {
        try {
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            return vectorStore.isHealthy() && ollamaService.isModelAvailable(ragConfiguration.getEmbeddingModel());
        } catch (Exception e) {
            log.warn("Retrieval service health check failed", e);
            return false;
        }
    }
    
    /**
     * 问题向量化
     */
    private List<Float> vectorizeQuery(String query) {
        try {
            return ollamaService.generateEmbedding(query, ragConfiguration.getEmbeddingModel());
        } catch (Exception e) {
            log.error("Failed to vectorize query: {}", query, e);
            throw new VectorStoreException("Failed to vectorize query", e);
        }
    }
    
    /**
     * 执行向量相似度搜索
     */
    private List<VectorRecord> performVectorSearch(List<Float> queryVector, int maxResults) {
        try {
            VectorStore vectorStore = vectorStoreFactory.getVectorStore();
            
            // 使用配置的相似度阈值进行搜索
            List<VectorRecord> results = vectorStore.similaritySearch(
                    queryVector, 
                    maxResults * 2, // 获取更多候选结果用于后续过滤
                    ragConfiguration.getSimilarityThreshold()
            );
            
            log.debug("Vector search returned {} results", results.size());
            return results;
            
        } catch (Exception e) {
            log.error("Failed to perform vector search", e);
            throw new VectorStoreException("Failed to perform vector search", e);
        }
    }
    
    /**
     * 构建检索结果
     */
    private List<RetrievalResult> buildRetrievalResults(List<VectorRecord> vectorResults, String query) {
        List<RetrievalResult> retrievalResults = new ArrayList<>();
        
        // 批量获取文档片段和元数据
        Map<String, DocumentChunk> chunkMap = getDocumentChunks(vectorResults);
        Map<String, DocumentMetadata> metadataMap = getDocumentMetadata(chunkMap.values());
        
        for (int i = 0; i < vectorResults.size(); i++) {
            VectorRecord vectorRecord = vectorResults.get(i);
            DocumentChunk chunk = chunkMap.get(vectorRecord.getChunkId());
            
            if (chunk == null) {
                log.warn("Document chunk not found for vector record: {}", vectorRecord.getChunkId());
                continue;
            }
            
            DocumentMetadata metadata = metadataMap.get(chunk.getDocumentId());
            
            // 提取匹配的关键词（简单实现）
            List<String> matchedKeywords = extractMatchedKeywords(query, chunk.getContent());
            
            RetrievalResult result = RetrievalResult.builder()
                    .chunk(chunk)
                    .score(vectorRecord.getScore())
                    .documentMetadata(metadata)
                    .matchedKeywords(matchedKeywords)
                    .rank(i + 1)
                    .aboveThreshold(vectorRecord.getScore() >= ragConfiguration.getSimilarityThreshold())
                    .retrievalMetadata(createRetrievalMetadata(vectorRecord, query))
                    .build();
            
            retrievalResults.add(result);
        }
        
        return retrievalResults;
    }
    
    /**
     * 排序和过滤结果
     */
    private List<RetrievalResult> sortAndFilterResults(List<RetrievalResult> results, int maxResults) {
        return results.stream()
                // 过滤低于阈值的结果
                .filter(RetrievalResult::isAboveThreshold)
                // 按相似度评分降序排序
                .sorted((a, b) -> Float.compare(b.getScore(), a.getScore()))
                // 限制结果数量
                .limit(maxResults)
                // 更新排名
                .peek(result -> result.setRank(results.indexOf(result) + 1))
                .collect(Collectors.toList());
    }
    
    /**
     * 根据相关性对结果进行排序
     */
    private List<RetrievalResult> rankByRelevance(List<RetrievalResult> results, String query) {
        try {
            List<Float> queryVector = vectorizeQuery(query);
            
            // 为每个结果计算与查询的相似度（如果没有向量信息）
            for (RetrievalResult result : results) {
                if (result.getScore() == 1.0f) { // 默认评分，需要重新计算
                    try {
                        List<Float> chunkVector = ollamaService.generateEmbedding(
                                result.getChunk().getContent(), 
                                ragConfiguration.getEmbeddingModel()
                        );
                        float similarity = calculateCosineSimilarity(queryVector, chunkVector);
                        result.setScore(similarity);
                    } catch (Exception e) {
                        log.warn("Failed to calculate similarity for chunk: {}", result.getChunk().getId(), e);
                        // 保持默认评分
                    }
                }
            }
            
            // 按相似度重新排序
            return results.stream()
                    .sorted((a, b) -> Float.compare(b.getScore(), a.getScore()))
                    .collect(Collectors.toList());
            
        } catch (Exception e) {
            log.warn("Failed to rank results by relevance, returning original order", e);
            return results;
        }
    }
    
    /**
     * 批量获取文档片段
     */
    private Map<String, DocumentChunk> getDocumentChunks(List<VectorRecord> vectorResults) {
        Map<String, DocumentChunk> chunkMap = new HashMap<>();
        
        for (VectorRecord vectorRecord : vectorResults) {
            try {
                DocumentChunk chunk = documentChunkMapper.findById(vectorRecord.getChunkId());
                if (chunk != null) {
                    chunkMap.put(vectorRecord.getChunkId(), chunk);
                }
            } catch (Exception e) {
                log.warn("Failed to get document chunk: {}", vectorRecord.getChunkId(), e);
            }
        }
        
        return chunkMap;
    }
    
    /**
     * 批量获取文档元数据
     */
    private Map<String, DocumentMetadata> getDocumentMetadata(Collection<DocumentChunk> chunks) {
        Map<String, DocumentMetadata> metadataMap = new HashMap<>();
        
        Set<String> documentIds = chunks.stream()
                .map(DocumentChunk::getDocumentId)
                .collect(Collectors.toSet());
        
        for (String documentId : documentIds) {
            try {
                DocumentMetadata metadata = documentMetadataMapper.findById(documentId);
                if (metadata != null) {
                    metadataMap.put(documentId, metadata);
                }
            } catch (Exception e) {
                log.warn("Failed to get document metadata: {}", documentId, e);
            }
        }
        
        return metadataMap;
    }
    
    /**
     * 提取匹配的关键词（简单实现）
     */
    private List<String> extractMatchedKeywords(String query, String content) {
        if (!StringUtils.hasText(query) || !StringUtils.hasText(content)) {
            return Collections.emptyList();
        }
        
        // 简单的关键词匹配实现
        String[] queryWords = query.toLowerCase().split("\\s+");
        String contentLower = content.toLowerCase();
        
        return Arrays.stream(queryWords)
                .filter(word -> word.length() > 2 && contentLower.contains(word))
                .distinct()
                .collect(Collectors.toList());
    }
    
    /**
     * 创建检索元数据
     */
    private Map<String, Object> createRetrievalMetadata(VectorRecord vectorRecord, String query) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("vector_id", vectorRecord.getId());
        metadata.put("retrieval_time", System.currentTimeMillis());
        metadata.put("query_length", query.length());
        metadata.put("content_length", vectorRecord.getContent().length());
        metadata.put("vector_dimension", vectorRecord.getDimension());
        return metadata;
    }
    
    /**
     * 计算余弦相似度
     */
    private float calculateCosineSimilarity(List<Float> vector1, List<Float> vector2) {
        if (vector1.size() != vector2.size()) {
            throw new IllegalArgumentException("Vectors must have the same dimension");
        }
        
        double dotProduct = 0.0;
        double norm1 = 0.0;
        double norm2 = 0.0;
        
        for (int i = 0; i < vector1.size(); i++) {
            dotProduct += vector1.get(i) * vector2.get(i);
            norm1 += vector1.get(i) * vector1.get(i);
            norm2 += vector2.get(i) * vector2.get(i);
        }
        
        if (norm1 == 0.0 || norm2 == 0.0) {
            return 0.0f;
        }
        
        return (float) (dotProduct / (Math.sqrt(norm1) * Math.sqrt(norm2)));
    }
}