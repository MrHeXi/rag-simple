package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.RAGConfiguration;
import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.VectorRecord;
import com.rag.knowledgebase.service.vector.VectorStore;
import com.rag.knowledgebase.service.vector.VectorStoreException;
import com.rag.knowledgebase.service.vector.VectorStoreFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 向量化服务
 * 
 * 负责将文档片段转换为向量并存储到向量数据库中。
 * 整合文档切片、向量生成和存储流程，支持批量处理。
 */
@Slf4j
@Service
public class VectorizationService {
    
    private final OllamaService ollamaService;
    private final VectorStoreFactory vectorStoreFactory;
    private final RAGConfiguration ragConfiguration;
    
    @Autowired
    public VectorizationService(OllamaService ollamaService,
                               VectorStoreFactory vectorStoreFactory,
                               RAGConfiguration ragConfiguration) {
        this.ollamaService = ollamaService;
        this.vectorStoreFactory = vectorStoreFactory;
        this.ragConfiguration = ragConfiguration;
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
     * 生成文本的嵌入向量
     */
    private List<Float> generateEmbedding(String text) {
        return ollamaService.generateEmbedding(text, ragConfiguration.getEmbeddingModel());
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