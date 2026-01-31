package com.rag.knowledgebase.service.vector;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.knowledgebase.model.VectorRecord;
import lombok.extern.slf4j.Slf4j;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.search.*;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

/**
 * H2+Lucene向量存储实现
 * 
 * 使用Apache Lucene实现向量存储和相似度搜索功能。
 * 适用于本地部署和小到中等规模的数据集。
 */
@Slf4j
@Component
public class LuceneVectorStore implements VectorStore {
    
    private static final String ID_FIELD = "id";
    private static final String CHUNK_ID_FIELD = "chunk_id";
    private static final String CONTENT_FIELD = "content";
    private static final String VECTOR_FIELD = "vector";
    private static final String METADATA_FIELD = "metadata";
    private static final String TIMESTAMP_FIELD = "timestamp";
    private static final String DOCUMENT_ID_FIELD = "document_id";
    
    @Value("${rag.lucene.index-path:./data/lucene-index}")
    private String indexPath;
    
    private Directory directory;
    private IndexWriter indexWriter;
    private SearcherManager searcherManager;
    private final StandardAnalyzer analyzer;
    private final ObjectMapper objectMapper;
    
    public LuceneVectorStore(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.analyzer = new StandardAnalyzer();
        this.indexPath = "./data/lucene-index"; // 默认路径
    }
    
    // 用于测试的构造函数
    public LuceneVectorStore(ObjectMapper objectMapper, String indexPath) {
        this.objectMapper = objectMapper;
        this.analyzer = new StandardAnalyzer();
        this.indexPath = indexPath;
    }
    
    @PostConstruct
    public void initialize() {
        try {
            Path indexDir = Paths.get(indexPath);
            directory = FSDirectory.open(indexDir);
            
            IndexWriterConfig config = new IndexWriterConfig(analyzer);
            config.setOpenMode(IndexWriterConfig.OpenMode.CREATE_OR_APPEND);
            
            indexWriter = new IndexWriter(directory, config);
            searcherManager = new SearcherManager(indexWriter, null);
            
            log.info("Initialized Lucene vector store at: {}", indexPath);
            
        } catch (IOException e) {
            log.error("Failed to initialize Lucene vector store", e);
            throw new VectorStoreException("Failed to initialize Lucene vector store", e);
        }
    }
    
    @PreDestroy
    public void cleanup() {
        try {
            if (searcherManager != null) {
                searcherManager.close();
            }
            if (indexWriter != null) {
                indexWriter.close();
            }
            if (directory != null) {
                directory.close();
            }
            analyzer.close();
            log.info("Lucene vector store cleanup completed");
            
        } catch (IOException e) {
            log.error("Error during Lucene vector store cleanup", e);
        }
    }
    
    @Override
    public void store(VectorRecord vectorRecord) {
        try {
            Document doc = createLuceneDocument(vectorRecord);
            
            // 使用ID作为唯一标识符进行更新或插入
            Term idTerm = new Term(ID_FIELD, vectorRecord.getId());
            indexWriter.updateDocument(idTerm, doc);
            indexWriter.commit();
            
            // 刷新搜索管理器
            searcherManager.maybeRefresh();
            
            log.debug("Stored vector record with ID: {}", vectorRecord.getId());
            
        } catch (IOException e) {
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
            for (VectorRecord record : vectorRecords) {
                Document doc = createLuceneDocument(record);
                Term idTerm = new Term(ID_FIELD, record.getId());
                indexWriter.updateDocument(idTerm, doc);
            }
            
            indexWriter.commit();
            searcherManager.maybeRefresh();
            
            log.info("Successfully stored {} vector records in batch", vectorRecords.size());
            
        } catch (IOException e) {
            log.error("Failed to store vector records in batch", e);
            throw new VectorStoreException("Failed to store vector records in batch", e);
        }
    }
    
    @Override
    public Optional<VectorRecord> findById(String id) {
        try {
            IndexSearcher searcher = searcherManager.acquire();
            try {
                Query query = new TermQuery(new Term(ID_FIELD, id));
                TopDocs topDocs = searcher.search(query, 1);
                
                if (topDocs.totalHits.value == 0) {
                    return Optional.empty();
                }
                
                Document doc = searcher.doc(topDocs.scoreDocs[0].doc);
                return Optional.of(buildVectorRecord(doc, topDocs.scoreDocs[0].score));
                
            } finally {
                searcherManager.release(searcher);
            }
            
        } catch (IOException e) {
            log.error("Failed to find vector record by ID: {}", id, e);
            throw new VectorStoreException("Failed to find vector record by ID", e);
        }
    }
    
    @Override
    public List<VectorRecord> findByChunkId(String chunkId) {
        try {
            IndexSearcher searcher = searcherManager.acquire();
            try {
                Query query = new TermQuery(new Term(CHUNK_ID_FIELD, chunkId));
                TopDocs topDocs = searcher.search(query, 100); // 假设一个chunk不会有超过100个向量
                
                List<VectorRecord> results = new ArrayList<>();
                for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                    Document doc = searcher.doc(scoreDoc.doc);
                    results.add(buildVectorRecord(doc, scoreDoc.score));
                }
                
                return results;
                
            } finally {
                searcherManager.release(searcher);
            }
            
        } catch (IOException e) {
            log.error("Failed to find vector records by chunk ID: {}", chunkId, e);
            throw new VectorStoreException("Failed to find vector records by chunk ID", e);
        }
    }
    
    @Override
    public List<VectorRecord> similaritySearch(List<Float> queryVector, int topK, double threshold) {
        try {
            IndexSearcher searcher = searcherManager.acquire();
            try {
                // 获取所有文档进行向量相似度计算
                Query matchAllQuery = new MatchAllDocsQuery();
                TopDocs allDocs = searcher.search(matchAllQuery, Integer.MAX_VALUE);
                
                List<ScoredVectorRecord> scoredRecords = new ArrayList<>();
                
                for (ScoreDoc scoreDoc : allDocs.scoreDocs) {
                    Document doc = searcher.doc(scoreDoc.doc);
                    VectorRecord record = buildVectorRecord(doc, scoreDoc.score);
                    
                    if (record.getVector() != null && !record.getVector().isEmpty()) {
                        double similarity = calculateCosineSimilarity(queryVector, record.getVector());
                        if (similarity >= threshold) {
                            record.setScore((float) similarity);
                            scoredRecords.add(new ScoredVectorRecord(record, similarity));
                        }
                    }
                }
                
                // 按相似度降序排序并返回topK结果
                return scoredRecords.stream()
                    .sorted((a, b) -> Double.compare(b.similarity, a.similarity))
                    .limit(topK)
                    .map(sr -> sr.record)
                    .collect(Collectors.toList());
                
            } finally {
                searcherManager.release(searcher);
            }
            
        } catch (IOException e) {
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
            Term idTerm = new Term(ID_FIELD, id);
            long deletedCount = indexWriter.deleteDocuments(idTerm);
            indexWriter.commit();
            searcherManager.maybeRefresh();
            
            boolean success = deletedCount > 0;
            if (success) {
                log.debug("Deleted vector record with ID: {}", id);
            } else {
                log.debug("Vector record with ID {} not found for deletion", id);
            }
            
            return success;
            
        } catch (IOException e) {
            log.error("Failed to delete vector record with ID: {}", id, e);
            throw new VectorStoreException("Failed to delete vector record", e);
        }
    }
    
    @Override
    public int deleteByDocumentId(String documentId) {
        try {
            Query query = new TermQuery(new Term(DOCUMENT_ID_FIELD, documentId));
            long deletedCount = indexWriter.deleteDocuments(query);
            indexWriter.commit();
            searcherManager.maybeRefresh();
            
            log.info("Deleted {} vector records for document ID: {}", deletedCount, documentId);
            return (int) deletedCount;
            
        } catch (IOException e) {
            log.error("Failed to delete vector records for document ID: {}", documentId, e);
            throw new VectorStoreException("Failed to delete vector records for document", e);
        }
    }
    
    @Override
    public long count() {
        try {
            IndexSearcher searcher = searcherManager.acquire();
            try {
                Query query = new MatchAllDocsQuery();
                TotalHitCountCollector collector = new TotalHitCountCollector();
                searcher.search(query, collector);
                return collector.getTotalHits();
                
            } finally {
                searcherManager.release(searcher);
            }
            
        } catch (IOException e) {
            log.error("Failed to count vector records", e);
            throw new VectorStoreException("Failed to count vector records", e);
        }
    }
    
    @Override
    public boolean isHealthy() {
        try {
            // 检查索引是否可读
            IndexSearcher searcher = searcherManager.acquire();
            try {
                Query query = new MatchAllDocsQuery();
                searcher.search(query, 1);
                return true;
            } finally {
                searcherManager.release(searcher);
            }
            
        } catch (Exception e) {
            log.warn("Lucene vector store health check failed", e);
            return false;
        }
    }
    
    @Override
    public void clear() {
        try {
            indexWriter.deleteAll();
            indexWriter.commit();
            searcherManager.maybeRefresh();
            
            log.warn("Cleared all vector records from Lucene index");
            
        } catch (IOException e) {
            log.error("Failed to clear vector records", e);
            throw new VectorStoreException("Failed to clear vector records", e);
        }
    }
    
    @Override
    public String getStorageType() {
        return "h2-lucene";
    }
    
    /**
     * 创建Lucene文档
     */
    private Document createLuceneDocument(VectorRecord vectorRecord) {
        Document doc = new Document();
        
        // 添加基本字段
        doc.add(new StringField(ID_FIELD, vectorRecord.getId(), Field.Store.YES));
        doc.add(new StringField(CHUNK_ID_FIELD, vectorRecord.getChunkId(), Field.Store.YES));
        doc.add(new TextField(CONTENT_FIELD, vectorRecord.getContent(), Field.Store.YES));
        doc.add(new LongPoint(TIMESTAMP_FIELD, vectorRecord.getTimestamp()));
        doc.add(new StoredField(TIMESTAMP_FIELD, vectorRecord.getTimestamp()));
        
        // 添加向量字段
        if (vectorRecord.getVector() != null && !vectorRecord.getVector().isEmpty()) {
            String vectorStr = vectorRecord.getVector().stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
            doc.add(new StoredField(VECTOR_FIELD, vectorStr));
        }
        
        // 添加元数据字段
        if (vectorRecord.getMetadata() != null) {
            try {
                String metadataJson = objectMapper.writeValueAsString(vectorRecord.getMetadata());
                doc.add(new StoredField(METADATA_FIELD, metadataJson));
                
                // 如果元数据中包含document_id，添加为可搜索字段
                String documentId = vectorRecord.getMetadata().get("document_id");
                if (documentId != null) {
                    doc.add(new StringField(DOCUMENT_ID_FIELD, documentId, Field.Store.YES));
                }
                
            } catch (JsonProcessingException e) {
                log.warn("Failed to serialize metadata for vector {}", vectorRecord.getId(), e);
                doc.add(new StoredField(METADATA_FIELD, "{}"));
            }
        }
        
        return doc;
    }
    
    /**
     * 从Lucene文档构建VectorRecord对象
     */
    private VectorRecord buildVectorRecord(Document doc, float score) {
        VectorRecord.VectorRecordBuilder builder = VectorRecord.builder()
            .id(doc.get(ID_FIELD))
            .chunkId(doc.get(CHUNK_ID_FIELD))
            .content(doc.get(CONTENT_FIELD))
            .score(score);
        
        // 解析时间戳
        String timestampStr = doc.get(TIMESTAMP_FIELD);
        if (timestampStr != null) {
            builder.timestamp(Long.parseLong(timestampStr));
        }
        
        // 解析向量
        String vectorStr = doc.get(VECTOR_FIELD);
        if (vectorStr != null && !vectorStr.isEmpty()) {
            try {
                List<Float> vector = Arrays.stream(vectorStr.split(","))
                    .map(Float::parseFloat)
                    .collect(Collectors.toList());
                builder.vector(vector).dimension(vector.size());
            } catch (NumberFormatException e) {
                log.warn("Failed to parse vector for record {}", doc.get(ID_FIELD), e);
            }
        }
        
        // 解析元数据
        String metadataStr = doc.get(METADATA_FIELD);
        if (metadataStr != null && !metadataStr.isEmpty()) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, String> metadata = objectMapper.readValue(metadataStr, Map.class);
                builder.metadata(metadata);
            } catch (JsonProcessingException e) {
                log.warn("Failed to deserialize metadata for vector {}", doc.get(ID_FIELD), e);
                builder.metadata(new HashMap<>());
            }
        }
        
        return builder.build();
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