package com.rag.knowledgebase.service.vector;

import com.rag.knowledgebase.model.VectorRecord;

import java.util.List;
import java.util.Optional;

/**
 * 向量存储抽象接口
 * 
 * 定义向量存储和检索的核心操作，支持多种后端实现（Redis Search、H2+Lucene等）。
 * 提供向量的存储、检索、删除和相似度搜索功能。
 */
public interface VectorStore {
    
    /**
     * 存储单个向量记录
     * 
     * @param vectorRecord 要存储的向量记录
     * @throws VectorStoreException 存储失败时抛出异常
     */
    void store(VectorRecord vectorRecord);
    
    /**
     * 批量存储向量记录
     * 
     * @param vectorRecords 要存储的向量记录列表
     * @throws VectorStoreException 存储失败时抛出异常
     */
    void storeBatch(List<VectorRecord> vectorRecords);
    
    /**
     * 根据ID检索向量记录
     * 
     * @param id 向量记录ID
     * @return 向量记录，如果不存在则返回空
     */
    Optional<VectorRecord> findById(String id);
    
    /**
     * 根据文档片段ID检索向量记录
     * 
     * @param chunkId 文档片段ID
     * @return 向量记录列表
     */
    List<VectorRecord> findByChunkId(String chunkId);
    
    /**
     * 执行向量相似度搜索
     * 
     * @param queryVector 查询向量
     * @param topK 返回最相似的K个结果
     * @param threshold 相似度阈值，低于此值的结果将被过滤
     * @return 按相似度降序排列的向量记录列表
     * @throws VectorStoreException 搜索失败时抛出异常
     */
    List<VectorRecord> similaritySearch(List<Float> queryVector, int topK, double threshold);
    
    /**
     * 执行向量相似度搜索（使用默认阈值）
     * 
     * @param queryVector 查询向量
     * @param topK 返回最相似的K个结果
     * @return 按相似度降序排列的向量记录列表
     * @throws VectorStoreException 搜索失败时抛出异常
     */
    List<VectorRecord> similaritySearch(List<Float> queryVector, int topK);
    
    /**
     * 删除指定ID的向量记录
     * 
     * @param id 向量记录ID
     * @return 是否删除成功
     */
    boolean delete(String id);
    
    /**
     * 删除指定文档的所有向量记录
     * 
     * @param documentId 文档ID
     * @return 删除的记录数量
     */
    int deleteByDocumentId(String documentId);
    
    /**
     * 获取向量存储中的记录总数
     * 
     * @return 记录总数
     */
    long count();
    
    /**
     * 检查向量存储是否健康可用
     * 
     * @return 是否健康
     */
    boolean isHealthy();
    
    /**
     * 清空所有向量记录（谨慎使用）
     */
    void clear();
    
    /**
     * 获取向量存储类型名称
     * 
     * @return 存储类型名称
     */
    String getStorageType();
}