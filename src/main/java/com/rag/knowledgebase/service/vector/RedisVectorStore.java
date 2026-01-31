package com.rag.knowledgebase.service.vector;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.knowledgebase.model.VectorRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Redis向量存储实现（简化版）
 * 
 * 使用Redis Hash存储向量数据，实现基本的存储和检索功能。
 * 注意：这是一个简化实现，不包含Redis Search的向量相似度搜索功能。
 */
@Slf4j
@Component
public class RedisVectorStore implements VectorStore {
    
    private static final String KEY_PREFIX = "vector:";
    private static final String CHUNK_INDEX_PREFIX = "chunk_index:";
    private static final String DOCUMENT_INDEX_PREFIX = "doc_index:";
    
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    
    public RedisVectorStore(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        log.info("Initialized Redis vector store (simplified version)");
    }
    
    @Override
    public void store(VectorRecord vectorRecord) {
        try {
            String key = KEY_PREFIX + vectorRecord.getId();
            
            // 序列化向量记录
            String serializedRecord = objectMapper.writeValueAsString(vectorRecord);
            redisTemplate.opsForValue().set(key, serializedRecord);
            
            // 创建索引
            createIndexes(vectorRecord);
            
            log.debug("Stored vector record with ID: {}", vectorRecord.getId());
            
        } catch (Exception e) {
            log.error("Failed to store vector record with ID: {}", vectorRecord.getId(), e);
            throw new VectorStoreException("Failed to store vector record", e);
        }
    }
    
    @Override
    public void storeBatch(List<VectorRecord> vectorRecords) {
        if (vectorRecords == null || vectorRecords.isEmpty()) {
            return;
        }
        
        try {
            Map<String, String> batch = new HashMap<>();
            
            for (VectorRecord record : vectorRecords) {
                String key = KEY_PREFIX + record.getId();
                String serializedRecord = objectMapper.writeValueAsString(record);
                batch.put(key, serializedRecord);
                
                // 创建索引
                createIndexes(record);
            }
            
            // 批量存储
            redisTemplate.opsForValue().multiSet(batch);
            
            log.info("Successfully stored {} vector records in batch", vectorRecords.size());
            
        } catch (Exception e) {
            log.error("Failed to store vector records in batch", e);
            throw new VectorStoreException("Failed to store vector records in batch", e);
        }
    }
    
    @Override
    public Optional<VectorRecord> findById(String id) {
        try {
            String key = KEY_PREFIX + id;
            String serializedRecord = (String) redisTemplate.opsForValue().get(key);
            
            if (serializedRecord == null) {
                return Optional.empty();
            }
            
            VectorRecord record = objectMapper.readValue(serializedRecord, VectorRecord.class);
            return Optional.of(record);
            
        } catch (Exception e) {
            log.error("Failed to find vector record by ID: {}", id, e);
            throw new VectorStoreException("Failed to find vector record by ID", e);
        }
    }
    
    @Override
    public List<VectorRecord> findByChunkId(String chunkId) {
        try {
            String indexKey = CHUNK_INDEX_PREFIX + chunkId;
            Set<Object> recordIds = redisTemplate.opsForSet().members(indexKey);
            
            if (recordIds == null || recordIds.isEmpty()) {
                return new ArrayList<>();
            }
            
            List<VectorRecord> results = new ArrayList<>();
            for (Object recordId : recordIds) {
                Optional<VectorRecord> record = findById(recordId.toString());
                record.ifPresent(results::add);
            }
            
            return results;
            
        } catch (Exception e) {
            log.error("Failed to find vector records by chunk ID: {}", chunkId, e);
            throw new VectorStoreException("Failed to find vector records by chunk ID", e);
        }
    }
    
    @Override
    public List<VectorRecord> similaritySearch(List<Float> queryVector, int topK, double threshold) {
        // 简化实现：返回所有记录并在内存中计算相似度
        // 注意：这不是高效的实现，仅用于演示
        log.warn("Using simplified similarity search - not recommended for production");
        
        try {
            Set<String> keys = redisTemplate.keys(KEY_PREFIX + "*");
            if (keys == null || keys.isEmpty()) {
                return new ArrayList<>();
            }
            
            List<ScoredVectorRecord> scoredRecords = new ArrayList<>();
            
            for (String key : keys) {
                String serializedRecord = (String) redisTemplate.opsForValue().get(key);
                if (serializedRecord != null) {
                    VectorRecord record = objectMapper.readValue(serializedRecord, VectorRecord.class);
                    
                    if (record.getVector() != null && !record.getVector().isEmpty()) {
                        double similarity = calculateCosineSimilarity(queryVector, record.getVector());
                        if (similarity >= threshold) {
                            record.setScore((float) similarity);
                            scoredRecords.add(new ScoredVectorRecord(record, similarity));
                        }
                    }
                }
            }
            
            // 按相似度降序排序并返回topK结果
            return scoredRecords.stream()
                .sorted((a, b) -> Double.compare(b.similarity, a.similarity))
                .limit(topK)
                .map(sr -> sr.record)
                .collect(Collectors.toList());
                
        } catch (Exception e) {
            log.error("Failed to perform similarity search", e);
            throw new VectorStoreException("Failed to perform similarity search", e);
        }
    }
    
    @Override
    public List<VectorRecord> similaritySearch(List<Float> queryVector, int topK) {
        return similaritySearch(queryVector, topK, 0.0);
    }
    
    @Override
    public boolean delete(String id) {
        try {
            String key = KEY_PREFIX + id;
            
            // 先获取记录以便清理索引
            Optional<VectorRecord> record = findById(id);
            
            Boolean deleted = redisTemplate.delete(key);
            
            if (deleted && record.isPresent()) {
                // 清理索引
                cleanupIndexes(record.get());
                log.debug("Deleted vector record with ID: {}", id);
                return true;
            } else {
                log.debug("Vector record with ID {} not found for deletion", id);
                return false;
            }
            
        } catch (Exception e) {
            log.error("Failed to delete vector record with ID: {}", id, e);
            throw new VectorStoreException("Failed to delete vector record", e);
        }
    }
    
    @Override
    public int deleteByDocumentId(String documentId) {
        try {
            String indexKey = DOCUMENT_INDEX_PREFIX + documentId;
            Set<Object> recordIds = redisTemplate.opsForSet().members(indexKey);
            
            if (recordIds == null || recordIds.isEmpty()) {
                return 0;
            }
            
            int deletedCount = 0;
            for (Object recordId : recordIds) {
                if (delete(recordId.toString())) {
                    deletedCount++;
                }
            }
            
            // 清理文档索引
            redisTemplate.delete(indexKey);
            
            log.info("Deleted {} vector records for document ID: {}", deletedCount, documentId);
            return deletedCount;
            
        } catch (Exception e) {
            log.error("Failed to delete vector records for document ID: {}", documentId, e);
            throw new VectorStoreException("Failed to delete vector records for document", e);
        }
    }
    
    @Override
    public long count() {
        try {
            Set<String> keys = redisTemplate.keys(KEY_PREFIX + "*");
            return keys != null ? keys.size() : 0;
            
        } catch (Exception e) {
            log.error("Failed to count vector records", e);
            throw new VectorStoreException("Failed to count vector records", e);
        }
    }
    
    @Override
    public boolean isHealthy() {
        try {
            // 简单的健康检查：尝试执行一个基本操作
            redisTemplate.hasKey("health_check");
            return true;
            
        } catch (Exception e) {
            log.warn("Redis vector store health check failed", e);
            return false;
        }
    }
    
    @Override
    public void clear() {
        try {
            Set<String> keys = redisTemplate.keys(KEY_PREFIX + "*");
            Set<String> chunkIndexKeys = redisTemplate.keys(CHUNK_INDEX_PREFIX + "*");
            Set<String> docIndexKeys = redisTemplate.keys(DOCUMENT_INDEX_PREFIX + "*");
            
            Set<String> allKeys = new HashSet<>();
            if (keys != null) allKeys.addAll(keys);
            if (chunkIndexKeys != null) allKeys.addAll(chunkIndexKeys);
            if (docIndexKeys != null) allKeys.addAll(docIndexKeys);
            
            if (!allKeys.isEmpty()) {
                redisTemplate.delete(allKeys);
                log.warn("Cleared {} vector records and indexes from Redis", allKeys.size());
            }
            
        } catch (Exception e) {
            log.error("Failed to clear vector records", e);
            throw new VectorStoreException("Failed to clear vector records", e);
        }
    }
    
    @Override
    public String getStorageType() {
        return "redis";
    }
    
    /**
     * 创建索引
     */
    private void createIndexes(VectorRecord vectorRecord) {
        // 创建chunk ID索引
        String chunkIndexKey = CHUNK_INDEX_PREFIX + vectorRecord.getChunkId();
        redisTemplate.opsForSet().add(chunkIndexKey, vectorRecord.getId());
        
        // 创建document ID索引（如果元数据中包含document_id）
        if (vectorRecord.getMetadata() != null) {
            String documentId = vectorRecord.getMetadata().get("document_id");
            if (documentId != null) {
                String docIndexKey = DOCUMENT_INDEX_PREFIX + documentId;
                redisTemplate.opsForSet().add(docIndexKey, vectorRecord.getId());
            }
        }
    }
    
    /**
     * 清理索引
     */
    private void cleanupIndexes(VectorRecord vectorRecord) {
        // 清理chunk ID索引
        String chunkIndexKey = CHUNK_INDEX_PREFIX + vectorRecord.getChunkId();
        redisTemplate.opsForSet().remove(chunkIndexKey, vectorRecord.getId());
        
        // 清理document ID索引
        if (vectorRecord.getMetadata() != null) {
            String documentId = vectorRecord.getMetadata().get("document_id");
            if (documentId != null) {
                String docIndexKey = DOCUMENT_INDEX_PREFIX + documentId;
                redisTemplate.opsForSet().remove(docIndexKey, vectorRecord.getId());
            }
        }
    }
    
    /**
     * 计算余弦相似度
     */
    private double calculateCosineSimilarity(List<Float> vector1, List<Float> vector2) {
        if (vector1.size() != vector2.size()) {
            throw new IllegalArgumentException("Vector dimensions must match");
        }
        
        double dotProduct = 0.0;
        double norm1 = 0.0;
        double norm2 = 0.0;
        
        for (int i = 0; i < vector1.size(); i++) {
            float v1 = vector1.get(i);
            float v2 = vector2.get(i);
            
            dotProduct += v1 * v2;
            norm1 += v1 * v1;
            norm2 += v2 * v2;
        }
        
        if (norm1 == 0.0 || norm2 == 0.0) {
            return 0.0;
        }
        
        return dotProduct / (Math.sqrt(norm1) * Math.sqrt(norm2));
    }
    
    /**
     * 用于排序的内部类
     */
    private static class ScoredVectorRecord {
        final VectorRecord record;
        final double similarity;
        
        ScoredVectorRecord(VectorRecord record, double similarity) {
            this.record = record;
            this.similarity = similarity;
        }
    }
}