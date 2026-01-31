package com.rag.knowledgebase.controller;

import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.ProcessingResult;
import com.rag.knowledgebase.model.UploadResponse;
import com.rag.knowledgebase.model.enums.ErrorCode;
import com.rag.knowledgebase.model.enums.ProcessingStatus;
import com.rag.knowledgebase.service.DocumentProcessingService;
import com.rag.knowledgebase.service.FileValidationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;

/**
 * 文档管理控制器
 * 
 * 提供文档上传、状态查询等API接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {
    
    private final DocumentProcessingService documentProcessingService;
    private final FileValidationService fileValidationService;
    
    /**
     * 上传文档
     * 
     * @param file 上传的文件
     * @return 上传响应
     */
    @PostMapping("/upload")
    public ResponseEntity<UploadResponse> uploadDocument(@RequestParam("file") MultipartFile file) {
        log.info("接收文档上传请求: {}", file.getOriginalFilename());
        
        // 文件验证
        fileValidationService.validateFile(file);
        
        ProcessingResult result = documentProcessingService.processDocument(file);
        
        UploadResponse response = UploadResponse.builder()
            .documentId(result.getDocumentId())
            .filename(file.getOriginalFilename())
            .status(result.getStatus())
            .message(result.isSuccess() ? "文档上传成功" : "文档处理失败")
            .fileSize(file.getSize())
            .chunkCount(result.getChunkCount())
            .processingTimeMs(result.getProcessingTimeMs())
            .build();
        
        if (result.isSuccess()) {
            log.info("文档上传成功: {} (ID: {})", file.getOriginalFilename(), result.getDocumentId());
            return ResponseEntity.ok(response);
        } else {
            log.warn("文档处理失败: {} - {}", file.getOriginalFilename(), result.getErrorMessage());
            response.setMessage(result.getErrorMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }
    
    /**
     * 查询文档处理状态
     * 
     * @param id 文档ID
     * @return 处理状态
     */
    @GetMapping("/{id}/status")
    public ResponseEntity<DocumentMetadata> getProcessingStatus(@PathVariable String id) {
        log.info("查询文档处理状态: {}", id);
        
        DocumentMetadata metadata = documentProcessingService.getDocumentMetadata(id);
        if (metadata == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
        }
        
        return ResponseEntity.ok(metadata);
    }
    
    /**
     * 获取文档详细信息
     * 
     * @param id 文档ID
     * @return 文档详细信息
     */
    @GetMapping("/{id}")
    public ResponseEntity<DocumentMetadata> getDocument(@PathVariable String id) {
        log.info("获取文档详细信息: {}", id);
        
        DocumentMetadata metadata = documentProcessingService.getDocumentMetadata(id);
        if (metadata == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
        }
        
        return ResponseEntity.ok(metadata);
    }
    
    /**
     * 获取所有文档列表
     * 
     * @return 文档列表
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getAllDocuments() {
        log.info("获取所有文档列表");
        
        // 这里可以添加分页和过滤功能
        Map<String, Object> response = new HashMap<>();
        response.put("message", "文档列表功能待实现");
        response.put("supportedFileTypes", fileValidationService.getSupportedFileTypes());
        response.put("maxFileSize", fileValidationService.getMaxFileSize());
        
        return ResponseEntity.ok(response);
    }
    
    /**
     * 删除文档
     * 
     * @param id 文档ID
     * @return 删除结果
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteDocument(@PathVariable String id) {
        log.info("删除文档: {}", id);
        
        // 检查文档是否存在
        DocumentMetadata metadata = documentProcessingService.getDocumentMetadata(id);
        if (metadata == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
        }
        
        // TODO: 实现文档删除逻辑
        Map<String, String> response = new HashMap<>();
        response.put("message", "文档删除功能待实现");
        response.put("documentId", id);
        
        return ResponseEntity.ok(response);
    }
}