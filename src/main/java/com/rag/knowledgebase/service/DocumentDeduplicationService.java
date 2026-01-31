package com.rag.knowledgebase.service;

import com.rag.knowledgebase.mapper.DocumentMetadataMapper;
import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.DeduplicationResult;
import com.rag.knowledgebase.model.enums.ProcessingStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 文档去重检测服务
 * 
 * 提供基于checksum的文档去重检测功能，支持单文件和批量检测。
 * 包含性能优化的缓存机制和详细的去重统计信息。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentDeduplicationService {
    
    private final DocumentMetadataMapper documentMetadataMapper;
    
    // 内存缓存，用于提高重复检查性能
    private final Map<String, DocumentMetadata> checksumCache = new ConcurrentHashMap<>();
    
    // 缓存最大大小
    private static final int MAX_CACHE_SIZE = 10000;
    
    /**
     * 检查单个文件是否重复
     * 
     * @param file 待检查的文件
     * @return 去重检测结果
     */
    public DeduplicationResult checkDuplicate(MultipartFile file) {
        log.debug("开始检查文件重复: {}", file.getOriginalFilename());
        
        try {
            String checksum = calculateChecksum(file);
            DocumentMetadata existingDoc = findByChecksumWithCache(checksum);
            
            DeduplicationResult result = DeduplicationResult.builder()
                .filename(file.getOriginalFilename())
                .fileSize(file.getSize())
                .checksum(checksum)
                .isDuplicate(existingDoc != null)
                .existingDocument(existingDoc)
                .build();
            
            if (existingDoc != null) {
                log.info("发现重复文档: {} -> 已存在文档ID: {}", 
                    file.getOriginalFilename(), existingDoc.getId());
            }
            
            return result;
            
        } catch (Exception e) {
            log.error("检查文件重复失败: {}", file.getOriginalFilename(), e);
            return DeduplicationResult.builder()
                .filename(file.getOriginalFilename())
                .fileSize(file.getSize())
                .isDuplicate(false)
                .errorMessage(e.getMessage())
                .build();
        }
    }
    
    /**
     * 批量检查文件重复
     * 
     * @param files 待检查的文件列表
     * @return 去重检测结果列表
     */
    public List<DeduplicationResult> checkDuplicates(List<MultipartFile> files) {
        log.info("开始批量检查文件重复，文件数量: {}", files.size());
        
        List<DeduplicationResult> results = new ArrayList<>();
        Map<String, Integer> checksumCount = new HashMap<>();
        
        // 首先计算所有文件的checksum
        Map<MultipartFile, String> fileChecksums = new HashMap<>();
        for (MultipartFile file : files) {
            try {
                String checksum = calculateChecksum(file);
                fileChecksums.put(file, checksum);
                checksumCount.merge(checksum, 1, Integer::sum);
            } catch (Exception e) {
                log.error("计算文件checksum失败: {}", file.getOriginalFilename(), e);
                results.add(DeduplicationResult.builder()
                    .filename(file.getOriginalFilename())
                    .fileSize(file.getSize())
                    .isDuplicate(false)
                    .errorMessage(e.getMessage())
                    .build());
            }
        }
        
        // 批量查询数据库中的重复文档
        Set<String> checksums = new HashSet<>(fileChecksums.values());
        Map<String, DocumentMetadata> existingDocs = batchFindByChecksums(checksums);
        
        // 生成检测结果
        for (MultipartFile file : files) {
            String checksum = fileChecksums.get(file);
            if (checksum == null) continue; // 跳过计算checksum失败的文件
            
            DocumentMetadata existingDoc = existingDocs.get(checksum);
            boolean isDuplicateInBatch = checksumCount.get(checksum) > 1;
            
            DeduplicationResult result = DeduplicationResult.builder()
                .filename(file.getOriginalFilename())
                .fileSize(file.getSize())
                .checksum(checksum)
                .isDuplicate(existingDoc != null || isDuplicateInBatch)
                .existingDocument(existingDoc)
                .isDuplicateInBatch(isDuplicateInBatch)
                .build();
            
            results.add(result);
        }
        
        log.info("批量去重检查完成，总文件: {}, 重复文件: {}", 
            files.size(), results.stream().mapToInt(r -> r.isDuplicate() ? 1 : 0).sum());
        
        return results;
    }
    
    /**
     * 获取去重统计信息
     * 
     * @return 去重统计结果
     */
    public DeduplicationStatistics getDeduplicationStatistics() {
        log.debug("获取去重统计信息");
        
        long totalDocuments = documentMetadataMapper.countAll();
        long completedDocuments = documentMetadataMapper.countByStatus(ProcessingStatus.COMPLETED);
        
        // 查询重复文档数量（通过checksum分组）
        List<DocumentMetadata> allDocs = documentMetadataMapper.findAll();
        Map<String, List<DocumentMetadata>> checksumGroups = allDocs.stream()
            .collect(Collectors.groupingBy(DocumentMetadata::getChecksum));
        
        long duplicateGroups = checksumGroups.entrySet().stream()
            .mapToLong(entry -> entry.getValue().size() > 1 ? 1 : 0)
            .sum();
        
        long duplicateDocuments = checksumGroups.entrySet().stream()
            .mapToLong(entry -> entry.getValue().size() > 1 ? entry.getValue().size() - 1 : 0)
            .sum();
        
        return DeduplicationStatistics.builder()
            .totalDocuments(totalDocuments)
            .completedDocuments(completedDocuments)
            .duplicateGroups(duplicateGroups)
            .duplicateDocuments(duplicateDocuments)
            .cacheSize(checksumCache.size())
            .build();
    }
    
    /**
     * 清理去重缓存
     */
    public void clearCache() {
        log.info("清理去重缓存，当前缓存大小: {}", checksumCache.size());
        checksumCache.clear();
    }
    
    /**
     * 预热缓存，加载最近的文档checksum
     * 
     * @param limit 加载数量限制
     */
    public void warmupCache(int limit) {
        log.info("开始预热去重缓存，限制数量: {}", limit);
        
        List<DocumentMetadata> recentDocs = documentMetadataMapper.findAll()
            .stream()
            .limit(limit)
            .collect(Collectors.toList());
        
        for (DocumentMetadata doc : recentDocs) {
            checksumCache.put(doc.getChecksum(), doc);
        }
        
        log.info("缓存预热完成，加载文档数量: {}", recentDocs.size());
    }
    
    /**
     * 计算文件SHA-256校验和
     */
    private String calculateChecksum(MultipartFile file) throws IOException, NoSuchAlgorithmException {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hash = md.digest(file.getBytes());
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }
    
    /**
     * 使用缓存查找文档
     */
    private DocumentMetadata findByChecksumWithCache(String checksum) {
        // 先检查缓存
        DocumentMetadata cached = checksumCache.get(checksum);
        if (cached != null) {
            log.debug("从缓存中找到文档: {}", checksum);
            return cached;
        }
        
        // 缓存未命中，查询数据库
        DocumentMetadata doc = documentMetadataMapper.findByChecksum(checksum);
        if (doc != null) {
            // 添加到缓存，但要控制缓存大小
            if (checksumCache.size() < MAX_CACHE_SIZE) {
                checksumCache.put(checksum, doc);
            } else {
                // 缓存已满，随机移除一个元素
                String randomKey = checksumCache.keySet().iterator().next();
                checksumCache.remove(randomKey);
                checksumCache.put(checksum, doc);
            }
            log.debug("从数据库查找到文档并加入缓存: {}", checksum);
        }
        
        return doc;
    }
    
    /**
     * 批量查询checksum对应的文档
     */
    private Map<String, DocumentMetadata> batchFindByChecksums(Set<String> checksums) {
        Map<String, DocumentMetadata> result = new HashMap<>();
        
        // 先从缓存中查找
        Set<String> uncachedChecksums = new HashSet<>();
        for (String checksum : checksums) {
            DocumentMetadata cached = checksumCache.get(checksum);
            if (cached != null) {
                result.put(checksum, cached);
            } else {
                uncachedChecksums.add(checksum);
            }
        }
        
        // 对于缓存中没有的，批量查询数据库
        if (!uncachedChecksums.isEmpty()) {
            List<DocumentMetadata> docs = documentMetadataMapper.findByChecksums(new ArrayList<>(uncachedChecksums));
            for (DocumentMetadata doc : docs) {
                result.put(doc.getChecksum(), doc);
                // 添加到缓存
                if (checksumCache.size() < MAX_CACHE_SIZE) {
                    checksumCache.put(doc.getChecksum(), doc);
                }
            }
        }
        
        log.debug("批量查询checksum完成，缓存命中: {}, 数据库查询: {}", 
            checksums.size() - uncachedChecksums.size(), uncachedChecksums.size());
        
        return result;
    }
    
    /**
     * 去重统计信息
     */
    public static class DeduplicationStatistics {
        private final long totalDocuments;
        private final long completedDocuments;
        private final long duplicateGroups;
        private final long duplicateDocuments;
        private final int cacheSize;
        
        private DeduplicationStatistics(DeduplicationStatisticsBuilder builder) {
            this.totalDocuments = builder.totalDocuments;
            this.completedDocuments = builder.completedDocuments;
            this.duplicateGroups = builder.duplicateGroups;
            this.duplicateDocuments = builder.duplicateDocuments;
            this.cacheSize = builder.cacheSize;
        }
        
        public static DeduplicationStatisticsBuilder builder() {
            return new DeduplicationStatisticsBuilder();
        }
        
        // Getters
        public long getTotalDocuments() { return totalDocuments; }
        public long getCompletedDocuments() { return completedDocuments; }
        public long getDuplicateGroups() { return duplicateGroups; }
        public long getDuplicateDocuments() { return duplicateDocuments; }
        public int getCacheSize() { return cacheSize; }
        public double getDuplicationRate() { 
            return totalDocuments > 0 ? (double) duplicateDocuments / totalDocuments : 0.0; 
        }
        
        public static class DeduplicationStatisticsBuilder {
            private long totalDocuments;
            private long completedDocuments;
            private long duplicateGroups;
            private long duplicateDocuments;
            private int cacheSize;
            
            public DeduplicationStatisticsBuilder totalDocuments(long totalDocuments) {
                this.totalDocuments = totalDocuments;
                return this;
            }
            
            public DeduplicationStatisticsBuilder completedDocuments(long completedDocuments) {
                this.completedDocuments = completedDocuments;
                return this;
            }
            
            public DeduplicationStatisticsBuilder duplicateGroups(long duplicateGroups) {
                this.duplicateGroups = duplicateGroups;
                return this;
            }
            
            public DeduplicationStatisticsBuilder duplicateDocuments(long duplicateDocuments) {
                this.duplicateDocuments = duplicateDocuments;
                return this;
            }
            
            public DeduplicationStatisticsBuilder cacheSize(int cacheSize) {
                this.cacheSize = cacheSize;
                return this;
            }
            
            public DeduplicationStatistics build() {
                return new DeduplicationStatistics(this);
            }
        }
    }
}