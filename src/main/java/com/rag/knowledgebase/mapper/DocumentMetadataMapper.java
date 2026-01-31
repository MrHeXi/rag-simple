package com.rag.knowledgebase.mapper;

import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.enums.ProcessingStatus;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 文档元数据映射器
 * 
 * 提供文档元数据的数据库操作接口。
 */
@Mapper
public interface DocumentMetadataMapper {
    
    /**
     * 插入文档元数据
     * 
     * @param metadata 文档元数据
     */
    @Insert("INSERT INTO document_metadata (id, filename, content_type, file_size, upload_time, status, checksum, total_chunks, title, summary, processing_start_time, processing_end_time, error_message) " +
            "VALUES (#{id}, #{filename}, #{contentType}, #{fileSize}, #{uploadTime}, #{status}, #{checksum}, #{totalChunks}, #{title}, #{summary}, #{processingStartTime}, #{processingEndTime}, #{errorMessage})")
    void insert(DocumentMetadata metadata);
    
    /**
     * 根据ID查询文档元数据
     * 
     * @param id 文档ID
     * @return 文档元数据
     */
    @Select("SELECT * FROM document_metadata WHERE id = #{id}")
    DocumentMetadata findById(String id);
    
    /**
     * 根据校验和查询文档元数据（用于去重检测）
     * 
     * @param checksum 文件校验和
     * @return 文档元数据
     */
    @Select("SELECT * FROM document_metadata WHERE checksum = #{checksum}")
    DocumentMetadata findByChecksum(String checksum);
    
    /**
     * 批量根据校验和查询文档元数据
     * 
     * @param checksums 文件校验和列表
     * @return 文档元数据列表
     */
    @Select("<script>" +
            "SELECT * FROM document_metadata WHERE checksum IN " +
            "<foreach collection='checksums' item='checksum' open='(' separator=',' close=')'>" +
            "#{checksum}" +
            "</foreach>" +
            "</script>")
    List<DocumentMetadata> findByChecksums(@Param("checksums") List<String> checksums);
    
    /**
     * 更新文档处理状态
     * 
     * @param id 文档ID
     * @param status 处理状态
     */
    @Update("UPDATE document_metadata SET status = #{status}, updated_at = CURRENT_TIMESTAMP WHERE id = #{id}")
    void updateStatus(@Param("id") String id, @Param("status") ProcessingStatus status);
    
    /**
     * 更新文档处理结果
     * 
     * @param metadata 文档元数据
     */
    @Update("UPDATE document_metadata SET status = #{status}, total_chunks = #{totalChunks}, title = #{title}, summary = #{summary}, " +
            "processing_start_time = #{processingStartTime}, processing_end_time = #{processingEndTime}, error_message = #{errorMessage}, " +
            "updated_at = CURRENT_TIMESTAMP WHERE id = #{id}")
    void updateProcessingResult(DocumentMetadata metadata);
    
    /**
     * 查询所有文档元数据
     * 
     * @return 文档元数据列表
     */
    @Select("SELECT * FROM document_metadata ORDER BY upload_time DESC")
    List<DocumentMetadata> findAll();
    
    /**
     * 根据状态查询文档元数据
     * 
     * @param status 处理状态
     * @return 文档元数据列表
     */
    @Select("SELECT * FROM document_metadata WHERE status = #{status} ORDER BY upload_time DESC")
    List<DocumentMetadata> findByStatus(ProcessingStatus status);
    
    /**
     * 删除文档元数据
     * 
     * @param id 文档ID
     */
    @Delete("DELETE FROM document_metadata WHERE id = #{id}")
    void deleteById(String id);
    
    /**
     * 统计文档总数
     * 
     * @return 文档总数
     */
    @Select("SELECT COUNT(*) FROM document_metadata")
    long countAll();
    
    /**
     * 根据状态统计文档数量
     * 
     * @param status 处理状态
     * @return 文档数量
     */
    @Select("SELECT COUNT(*) FROM document_metadata WHERE status = #{status}")
    long countByStatus(ProcessingStatus status);
}