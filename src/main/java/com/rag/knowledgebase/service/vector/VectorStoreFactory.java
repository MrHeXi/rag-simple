package com.rag.knowledgebase.service.vector;

import com.rag.knowledgebase.config.RAGConfiguration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 向量存储工厂类
 * 
 * 根据配置动态选择向量存储实现（Redis Search或H2+Lucene）。
 * 支持运行时切换不同的向量存储后端。
 */
@Slf4j
@Component
public class VectorStoreFactory {
    
    private final RAGConfiguration ragConfiguration;
    private final RedisVectorStore redisVectorStore;
    private final LuceneVectorStore luceneVectorStore;
    
    @Autowired
    public VectorStoreFactory(RAGConfiguration ragConfiguration,
                             RedisVectorStore redisVectorStore,
                             LuceneVectorStore luceneVectorStore) {
        this.ragConfiguration = ragConfiguration;
        this.redisVectorStore = redisVectorStore;
        this.luceneVectorStore = luceneVectorStore;
    }
    
    /**
     * 获取当前配置的向量存储实现
     * 
     * @return 向量存储实现实例
     * @throws VectorStoreException 如果配置的存储类型不支持
     */
    public VectorStore getVectorStore() {
        String vectorDatabase = ragConfiguration.getVectorDatabase();
        
        switch (vectorDatabase.toLowerCase()) {
            case "redis":
                log.debug("Using Redis vector store");
                return redisVectorStore;
                
            case "h2-lucene":
                log.debug("Using H2+Lucene vector store");
                return luceneVectorStore;
                
            default:
                log.error("Unsupported vector database type: {}", vectorDatabase);
                throw new VectorStoreException(
                    "Unsupported vector database type: " + vectorDatabase + 
                    ". Supported types are: redis, h2-lucene"
                );
        }
    }
    
    /**
     * 获取指定类型的向量存储实现
     * 
     * @param storageType 存储类型（redis 或 h2-lucene）
     * @return 向量存储实现实例
     * @throws VectorStoreException 如果指定的存储类型不支持
     */
    public VectorStore getVectorStore(String storageType) {
        switch (storageType.toLowerCase()) {
            case "redis":
                return redisVectorStore;
                
            case "h2-lucene":
                return luceneVectorStore;
                
            default:
                throw new VectorStoreException(
                    "Unsupported vector database type: " + storageType + 
                    ". Supported types are: redis, h2-lucene"
                );
        }
    }
    
    /**
     * 检查指定存储类型是否可用
     * 
     * @param storageType 存储类型
     * @return 是否可用
     */
    public boolean isStorageTypeAvailable(String storageType) {
        try {
            VectorStore vectorStore = getVectorStore(storageType);
            return vectorStore.isHealthy();
        } catch (Exception e) {
            log.warn("Storage type {} is not available: {}", storageType, e.getMessage());
            return false;
        }
    }
    
    /**
     * 获取当前配置的存储类型
     * 
     * @return 存储类型名称
     */
    public String getCurrentStorageType() {
        return ragConfiguration.getVectorDatabase();
    }
    
    /**
     * 获取所有支持的存储类型
     * 
     * @return 支持的存储类型列表
     */
    public String[] getSupportedStorageTypes() {
        return new String[]{"redis", "h2-lucene"};
    }
}