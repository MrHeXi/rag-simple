package com.rag.knowledgebase.service.chunking;

import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;

import java.util.List;

/**
 * 文档切片策略接口
 * 
 * 定义不同的文档切片算法，支持可配置的切片大小和重叠策略。
 * 实现类可以提供不同的切片算法，如固定大小切片、语义切片、段落切片等。
 */
public interface ChunkingStrategy {
    
    /**
     * 对文档内容进行切片处理
     * 
     * @param content 文档文本内容
     * @param metadata 文档元数据
     * @param chunkSize 切片大小
     * @param overlap 重叠大小
     * @return 文档片段列表
     */
    List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata, int chunkSize, int overlap);
    
    /**
     * 获取策略名称
     * 
     * @return 策略名称
     */
    String getStrategyName();
    
    /**
     * 获取策略描述
     * 
     * @return 策略描述
     */
    String getDescription();
    
    /**
     * 验证切片参数是否有效
     * 
     * @param chunkSize 切片大小
     * @param overlap 重叠大小
     * @return 是否有效
     */
    default boolean validateParameters(int chunkSize, int overlap) {
        return chunkSize > 0 && overlap >= 0 && overlap < chunkSize;
    }
}