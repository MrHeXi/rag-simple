package com.rag.knowledgebase.mapper;

import com.rag.knowledgebase.model.DocumentChunk;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 文档片段映射器
 * 
 * 提供文档片段的数据库操作接口。
 */
@Mapper
public interface DocumentChunkMapper {
    
    /**
     * 插入文档片段
     * 
     * @param chunk 文档片段
     */
    @Insert("INSERT INTO document_chunk (id, document_id, content, chunk_index, start_position, end_position, metadata, title, type, importance) " +
            "VALUES (#{id}, #{documentId}, #{content}, #{chunkIndex}, #{startPosition}, #{endPosition}, #{metadata,typeHandler=com.rag.knowledgebase.config.typehandler.JsonTypeHandler}, #{title}, #{type}, #{importance})")
    void insert(DocumentChunk chunk);
    
    /**
     * 批量插入文档片段
     * 
     * @param chunks 文档片段列表
     */
    @Insert("<script>" +
            "INSERT INTO document_chunk (id, document_id, content, chunk_index, start_position, end_position, metadata, title, type, importance) VALUES " +
            "<foreach collection='list' item='chunk' separator=','>" +
            "(#{chunk.id}, #{chunk.documentId}, #{chunk.content}, #{chunk.chunkIndex}, #{chunk.startPosition}, #{chunk.endPosition}, " +
            "#{chunk.metadata,typeHandler=com.rag.knowledgebase.config.typehandler.JsonTypeHandler}, #{chunk.title}, #{chunk.type}, #{chunk.importance})" +
            "</foreach>" +
            "</script>")
    void insertBatch(List<DocumentChunk> chunks);
    
    /**
     * 根据ID查询文档片段
     * 
     * @param id 片段ID
     * @return 文档片段
     */
    @Select("SELECT * FROM document_chunk WHERE id = #{id}")
    @Results({
        @Result(property = "metadata", column = "metadata", typeHandler = com.rag.knowledgebase.config.typehandler.JsonTypeHandler.class)
    })
    DocumentChunk findById(String id);
    
    /**
     * 根据文档ID查询所有片段
     * 
     * @param documentId 文档ID
     * @return 文档片段列表
     */
    @Select("SELECT * FROM document_chunk WHERE document_id = #{documentId} ORDER BY chunk_index")
    @Results({
        @Result(property = "metadata", column = "metadata", typeHandler = com.rag.knowledgebase.config.typehandler.JsonTypeHandler.class)
    })
    List<DocumentChunk> findByDocumentId(String documentId);
    
    /**
     * 根据文档ID和片段索引查询片段
     * 
     * @param documentId 文档ID
     * @param chunkIndex 片段索引
     * @return 文档片段
     */
    @Select("SELECT * FROM document_chunk WHERE document_id = #{documentId} AND chunk_index = #{chunkIndex}")
    @Results({
        @Result(property = "metadata", column = "metadata", typeHandler = com.rag.knowledgebase.config.typehandler.JsonTypeHandler.class)
    })
    DocumentChunk findByDocumentIdAndIndex(@Param("documentId") String documentId, @Param("chunkIndex") int chunkIndex);
    
    /**
     * 更新文档片段
     * 
     * @param chunk 文档片段
     */
    @Update("UPDATE document_chunk SET content = #{content}, metadata = #{metadata,typeHandler=com.rag.knowledgebase.config.typehandler.JsonTypeHandler}, " +
            "title = #{title}, type = #{type}, importance = #{importance} WHERE id = #{id}")
    void update(DocumentChunk chunk);
    
    /**
     * 删除文档的所有片段
     * 
     * @param documentId 文档ID
     */
    @Delete("DELETE FROM document_chunk WHERE document_id = #{documentId}")
    void deleteByDocumentId(String documentId);
    
    /**
     * 删除指定片段
     * 
     * @param id 片段ID
     */
    @Delete("DELETE FROM document_chunk WHERE id = #{id}")
    void deleteById(String id);
    
    /**
     * 统计文档的片段数量
     * 
     * @param documentId 文档ID
     * @return 片段数量
     */
    @Select("SELECT COUNT(*) FROM document_chunk WHERE document_id = #{documentId}")
    int countByDocumentId(String documentId);
    
    /**
     * 查询所有片段（分页）
     * 
     * @param offset 偏移量
     * @param limit 限制数量
     * @return 文档片段列表
     */
    @Select("SELECT * FROM document_chunk ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    @Results({
        @Result(property = "metadata", column = "metadata", typeHandler = com.rag.knowledgebase.config.typehandler.JsonTypeHandler.class)
    })
    List<DocumentChunk> findAllWithPagination(@Param("offset") int offset, @Param("limit") int limit);
    
    /**
     * 统计所有片段数量
     * 
     * @return 片段总数
     */
    @Select("SELECT COUNT(*) FROM document_chunk")
    long countAll();
}