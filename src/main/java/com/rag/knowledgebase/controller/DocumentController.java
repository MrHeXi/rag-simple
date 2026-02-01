package com.rag.knowledgebase.controller;

import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.mapper.DocumentChunkMapper;
import com.rag.knowledgebase.mapper.DocumentMetadataMapper;
import com.rag.knowledgebase.model.DocumentChunk;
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

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 文档管理控制器
 * 
 * 提供完整的文档管理API，包括文档上传、状态查询、列表管理、删除等功能。
 * 支持单文件和批量文件操作，提供详细的上传进度和状态反馈。
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {
    
    private final DocumentProcessingService documentProcessingService;
    private final FileValidationService fileValidationService;
    private final DocumentMetadataMapper documentMetadataMapper;
    private final DocumentChunkMapper documentChunkMapper;
    
    /**
     * 上传单个文档
     * 
     * @param file 上传的文件
     * @return 上传响应，包含文档ID、处理状态和进度信息
     */
    @PostMapping("/upload")
    public ResponseEntity<UploadResponse> uploadDocument(@RequestParam("file") MultipartFile file) {
        log.info("接收文档上传请求: {}, 大小: {} bytes", file.getOriginalFilename(), file.getSize());
        
        try {
            // 文件验证
            fileValidationService.validateFile(file);
            
            // 处理文档
            ProcessingResult result = documentProcessingService.processDocument(file);
            
            // 构建响应
            UploadResponse response = UploadResponse.builder()
                .documentId(result.getDocumentId())
                .filename(file.getOriginalFilename())
                .status(result.getStatus())
                .fileSize(file.getSize())
                .uploadTime(LocalDateTime.now())
                .success(result.isSuccess())
                .chunkCount(result.getChunkCount())
                .processingTimeMs(result.getProcessingTimeMs())
                .build();
            
            if (result.isSuccess()) {
                response.setMessage("文档上传并处理成功");
                log.info("文档上传成功: {} (ID: {}), 生成 {} 个片段, 耗时 {} ms", 
                    file.getOriginalFilename(), result.getDocumentId(), 
                    result.getChunkCount(), result.getProcessingTimeMs());
                return ResponseEntity.ok(response);
            } else {
                response.setMessage(result.getErrorMessage());
                response.setErrorCode(result.getStatus().name());
                log.warn("文档处理失败: {} - {}", file.getOriginalFilename(), result.getErrorMessage());
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
            }
            
        } catch (RAGException e) {
            log.error("文档上传失败: {} - {}", file.getOriginalFilename(), e.getMessage());
            UploadResponse errorResponse = UploadResponse.builder()
                .filename(file.getOriginalFilename())
                .fileSize(file.getSize())
                .uploadTime(LocalDateTime.now())
                .success(false)
                .status(ProcessingStatus.FAILED)
                .message(e.getUserMessage())
                .errorCode(e.getErrorCode().getCode())
                .build();
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse);
        } catch (Exception e) {
            log.error("文档上传异常: {} - {}", file.getOriginalFilename(), e.getMessage(), e);
            UploadResponse errorResponse = UploadResponse.builder()
                .filename(file.getOriginalFilename())
                .fileSize(file.getSize())
                .uploadTime(LocalDateTime.now())
                .success(false)
                .status(ProcessingStatus.FAILED)
                .message("文档上传失败: " + e.getMessage())
                .errorCode(ErrorCode.UNKNOWN_ERROR.getCode())
                .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }
    
    /**
     * 批量上传文档
     * 
     * @param files 上传的文件列表
     * @return 批量上传响应
     */
    @PostMapping("/batch-upload")
    public ResponseEntity<Map<String, Object>> batchUploadDocuments(@RequestParam("files") List<MultipartFile> files) {
        log.info("接收批量文档上传请求，文件数量: {}", files.size());
        
        if (files.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", "没有选择文件"
            ));
        }
        
        try {
            // 批量处理文档
            List<ProcessingResult> results = documentProcessingService.processDocuments(files);
            
            // 统计结果
            long successCount = results.stream().mapToLong(r -> r.isSuccess() ? 1 : 0).sum();
            long failureCount = results.size() - successCount;
            
            // 构建响应
            List<UploadResponse> responses = new ArrayList<>();
            for (int i = 0; i < files.size(); i++) {
                MultipartFile file = files.get(i);
                ProcessingResult result = results.get(i);
                
                UploadResponse response = UploadResponse.builder()
                    .documentId(result.getDocumentId())
                    .filename(file.getOriginalFilename())
                    .status(result.getStatus())
                    .fileSize(file.getSize())
                    .uploadTime(LocalDateTime.now())
                    .success(result.isSuccess())
                    .message(result.isSuccess() ? "处理成功" : result.getErrorMessage())
                    .chunkCount(result.getChunkCount())
                    .processingTimeMs(result.getProcessingTimeMs())
                    .build();
                
                if (!result.isSuccess()) {
                    response.setErrorCode(result.getStatus().name());
                }
                
                responses.add(response);
            }
            
            Map<String, Object> batchResponse = new HashMap<>();
            batchResponse.put("success", successCount > 0);
            batchResponse.put("totalFiles", files.size());
            batchResponse.put("successCount", successCount);
            batchResponse.put("failureCount", failureCount);
            batchResponse.put("results", responses);
            batchResponse.put("message", String.format("批量上传完成: 成功 %d 个，失败 %d 个", successCount, failureCount));
            
            log.info("批量文档上传完成: 总数 {}, 成功 {}, 失败 {}", files.size(), successCount, failureCount);
            
            return ResponseEntity.ok(batchResponse);
            
        } catch (Exception e) {
            log.error("批量文档上传异常: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "success", false,
                "message", "批量上传失败: " + e.getMessage(),
                "errorCode", ErrorCode.UNKNOWN_ERROR.getCode()
            ));
        }
    }
    
    /**
     * 查询文档处理状态
     * 
     * @param id 文档ID
     * @return 文档处理状态和详细信息
     */
    @GetMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> getProcessingStatus(@PathVariable String id) {
        log.info("查询文档处理状态: {}", id);
        
        try {
            DocumentMetadata metadata = documentMetadataMapper.findById(id);
            if (metadata == null) {
                throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
            }
            
            // 构建状态响应
            Map<String, Object> statusResponse = new HashMap<>();
            statusResponse.put("documentId", metadata.getId());
            statusResponse.put("filename", metadata.getFilename());
            statusResponse.put("status", metadata.getStatus());
            statusResponse.put("statusDescription", metadata.getStatus().getDescription());
            statusResponse.put("uploadTime", metadata.getUploadTime());
            statusResponse.put("processingStartTime", metadata.getProcessingStartTime());
            statusResponse.put("processingEndTime", metadata.getProcessingEndTime());
            statusResponse.put("totalChunks", metadata.getTotalChunks());
            statusResponse.put("fileSize", metadata.getFileSize());
            statusResponse.put("contentType", metadata.getContentType());
            
            // 计算处理进度
            double progress = calculateProcessingProgress(metadata.getStatus());
            statusResponse.put("progress", progress);
            statusResponse.put("progressDescription", getProgressDescription(metadata.getStatus()));
            
            // 如果处理失败，包含错误信息
            if (metadata.getStatus() == ProcessingStatus.FAILED && metadata.getErrorMessage() != null) {
                statusResponse.put("errorMessage", metadata.getErrorMessage());
            }
            
            // 如果处理完成，计算处理时间
            if (metadata.getProcessingStartTime() != null && metadata.getProcessingEndTime() != null) {
                long processingTimeMs = java.time.Duration.between(
                    metadata.getProcessingStartTime(), 
                    metadata.getProcessingEndTime()
                ).toMillis();
                statusResponse.put("processingTimeMs", processingTimeMs);
            }
            
            return ResponseEntity.ok(statusResponse);
            
        } catch (RAGException e) {
            log.warn("查询文档状态失败: {} - {}", id, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("查询文档状态异常: {} - {}", id, e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "查询文档状态失败: " + e.getMessage());
        }
    }
    
    /**
     * 计算处理进度百分比
     */
    private double calculateProcessingProgress(ProcessingStatus status) {
        switch (status) {
            case UPLOADED:
                return 10.0;
            case PARSING:
                return 30.0;
            case CHUNKING:
                return 60.0;
            case VECTORIZING:
                return 80.0;
            case COMPLETED:
                return 100.0;
            case FAILED:
                return 0.0;
            default:
                return 0.0;
        }
    }
    
    /**
     * 获取进度描述
     */
    private String getProgressDescription(ProcessingStatus status) {
        switch (status) {
            case UPLOADED:
                return "文件已上传，等待处理";
            case PARSING:
                return "正在解析文档内容";
            case CHUNKING:
                return "正在进行文档切片";
            case VECTORIZING:
                return "正在生成向量表示";
            case COMPLETED:
                return "处理完成";
            case FAILED:
                return "处理失败";
            default:
                return "未知状态";
        }
    }
    
    /**
     * 获取文档详细信息
     * 
     * @param id 文档ID
     * @return 文档详细信息，包括元数据和片段统计
     */
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getDocument(@PathVariable String id) {
        log.info("获取文档详细信息: {}", id);
        
        try {
            DocumentMetadata metadata = documentMetadataMapper.findById(id);
            if (metadata == null) {
                throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
            }
            
            // 获取文档片段信息
            List<DocumentChunk> chunks = documentChunkMapper.findByDocumentId(id);
            
            // 构建详细信息响应
            Map<String, Object> documentInfo = new HashMap<>();
            documentInfo.put("metadata", metadata);
            documentInfo.put("chunkCount", chunks.size());
            documentInfo.put("chunks", chunks.stream().map(chunk -> {
                Map<String, Object> chunkInfo = new HashMap<>();
                chunkInfo.put("id", chunk.getId());
                chunkInfo.put("chunkIndex", chunk.getChunkIndex());
                chunkInfo.put("contentLength", chunk.getContent().length());
                chunkInfo.put("startPosition", chunk.getStartPosition());
                chunkInfo.put("endPosition", chunk.getEndPosition());
                return chunkInfo;
            }).collect(Collectors.toList()));
            
            // 计算文档统计信息
            int totalContentLength = chunks.stream().mapToInt(chunk -> chunk.getContent().length()).sum();
            documentInfo.put("totalContentLength", totalContentLength);
            documentInfo.put("averageChunkSize", chunks.isEmpty() ? 0 : totalContentLength / chunks.size());
            
            return ResponseEntity.ok(documentInfo);
            
        } catch (RAGException e) {
            log.warn("获取文档信息失败: {} - {}", id, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("获取文档信息异常: {} - {}", id, e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "获取文档信息失败: " + e.getMessage());
        }
    }
    
    /**
     * 获取文档内容片段
     * 
     * @param id 文档ID
     * @param chunkIndex 片段索引（可选）
     * @return 文档片段内容
     */
    @GetMapping("/{id}/chunks")
    public ResponseEntity<Map<String, Object>> getDocumentChunks(
            @PathVariable String id,
            @RequestParam(required = false) Integer chunkIndex) {
        log.info("获取文档片段: {}, 片段索引: {}", id, chunkIndex);
        
        try {
            // 验证文档存在
            DocumentMetadata metadata = documentMetadataMapper.findById(id);
            if (metadata == null) {
                throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
            }
            
            List<DocumentChunk> chunks = documentChunkMapper.findByDocumentId(id);
            
            Map<String, Object> response = new HashMap<>();
            response.put("documentId", id);
            response.put("filename", metadata.getFilename());
            response.put("totalChunks", chunks.size());
            
            if (chunkIndex != null) {
                // 返回特定片段
                Optional<DocumentChunk> targetChunk = chunks.stream()
                    .filter(chunk -> chunk.getChunkIndex() == chunkIndex)
                    .findFirst();
                
                if (targetChunk.isPresent()) {
                    response.put("chunk", targetChunk.get());
                } else {
                    throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, 
                        String.format("文档片段不存在: 文档ID=%s, 片段索引=%d", id, chunkIndex));
                }
            } else {
                // 返回所有片段
                response.put("chunks", chunks);
            }
            
            return ResponseEntity.ok(response);
            
        } catch (RAGException e) {
            log.warn("获取文档片段失败: {} - {}", id, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("获取文档片段异常: {} - {}", id, e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "获取文档片段失败: " + e.getMessage());
        }
    }
    
    /**
     * 获取文档列表（支持分页和过滤）
     * 
     * @param page 页码（从0开始）
     * @param size 每页大小
     * @param status 状态过滤（可选）
     * @param search 搜索关键词（可选）
     * @return 分页的文档列表
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getAllDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) ProcessingStatus status,
            @RequestParam(required = false) String search) {
        log.info("获取文档列表: page={}, size={}, status={}, search={}", page, size, status, search);
        
        try {
            // 获取文档列表
            List<DocumentMetadata> allDocuments;
            if (status != null) {
                allDocuments = documentMetadataMapper.findByStatus(status);
            } else {
                allDocuments = documentMetadataMapper.findAll();
            }
            
            // 应用搜索过滤
            if (search != null && !search.trim().isEmpty()) {
                String searchLower = search.toLowerCase();
                allDocuments = allDocuments.stream()
                    .filter(doc -> doc.getFilename().toLowerCase().contains(searchLower) ||
                                  (doc.getTitle() != null && doc.getTitle().toLowerCase().contains(searchLower)))
                    .collect(Collectors.toList());
            }
            
            // 应用分页
            int totalElements = allDocuments.size();
            int start = page * size;
            int end = Math.min(start + size, totalElements);
            
            List<DocumentMetadata> pageContent = new ArrayList<>();
            if (start < totalElements) {
                pageContent = allDocuments.subList(start, end);
            }
            
            // 计算分页信息
            int totalPages = (int) Math.ceil((double) totalElements / size);
            boolean hasNext = (page + 1) < totalPages;
            boolean hasPrevious = page > 0;
            
            // 构建响应
            Map<String, Object> response = new HashMap<>();
            response.put("documents", pageContent);
            response.put("totalElements", totalElements);
            response.put("totalPages", totalPages);
            response.put("currentPage", page);
            response.put("pageSize", size);
            response.put("hasNext", hasNext);
            response.put("hasPrevious", hasPrevious);
            
            // 添加统计信息
            Map<String, Long> statistics = new HashMap<>();
            statistics.put("total", documentMetadataMapper.countAll());
            statistics.put("completed", documentMetadataMapper.countByStatus(ProcessingStatus.COMPLETED));
            statistics.put("processing", documentMetadataMapper.countByStatus(ProcessingStatus.PARSING) +
                                       documentMetadataMapper.countByStatus(ProcessingStatus.CHUNKING) +
                                       documentMetadataMapper.countByStatus(ProcessingStatus.VECTORIZING));
            statistics.put("failed", documentMetadataMapper.countByStatus(ProcessingStatus.FAILED));
            response.put("statistics", statistics);
            
            // 添加系统信息
            Map<String, Object> systemInfo = new HashMap<>();
            systemInfo.put("supportedFileTypes", fileValidationService.getSupportedFileTypes());
            systemInfo.put("maxFileSize", fileValidationService.getMaxFileSize());
            response.put("systemInfo", systemInfo);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("获取文档列表异常: {}", e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "获取文档列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 搜索文档
     * 
     * @param query 搜索查询
     * @param page 页码
     * @param size 每页大小
     * @return 搜索结果
     */
    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> searchDocuments(
            @RequestParam String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        log.info("搜索文档: query={}, page={}, size={}", query, page, size);
        
        if (query == null || query.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", "搜索查询不能为空"
            ));
        }
        
        try {
            // 获取所有文档并进行搜索过滤
            List<DocumentMetadata> allDocuments = documentMetadataMapper.findAll();
            String queryLower = query.toLowerCase();
            
            List<DocumentMetadata> searchResults = allDocuments.stream()
                .filter(doc -> {
                    // 搜索文件名、标题、摘要
                    return doc.getFilename().toLowerCase().contains(queryLower) ||
                           (doc.getTitle() != null && doc.getTitle().toLowerCase().contains(queryLower)) ||
                           (doc.getSummary() != null && doc.getSummary().toLowerCase().contains(queryLower));
                })
                .collect(Collectors.toList());
            
            // 应用分页
            int totalResults = searchResults.size();
            int start = page * size;
            int end = Math.min(start + size, totalResults);
            
            List<DocumentMetadata> pageContent = new ArrayList<>();
            if (start < totalResults) {
                pageContent = searchResults.subList(start, end);
            }
            
            // 计算分页信息
            int totalPages = (int) Math.ceil((double) totalResults / size);
            boolean hasNext = (page + 1) < totalPages;
            boolean hasPrevious = page > 0;
            
            // 构建响应
            Map<String, Object> response = new HashMap<>();
            response.put("query", query);
            response.put("results", pageContent);
            response.put("totalResults", totalResults);
            response.put("totalPages", totalPages);
            response.put("currentPage", page);
            response.put("pageSize", size);
            response.put("hasNext", hasNext);
            response.put("hasPrevious", hasPrevious);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("搜索文档异常: {}", e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "搜索文档失败: " + e.getMessage());
        }
    }
    
    /**
     * 删除文档
     * 
     * @param id 文档ID
     * @return 删除结果
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> deleteDocument(@PathVariable String id) {
        log.info("删除文档: {}", id);
        
        try {
            // 检查文档是否存在
            DocumentMetadata metadata = documentMetadataMapper.findById(id);
            if (metadata == null) {
                throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + id);
            }
            
            // 删除文档片段
            List<DocumentChunk> chunks = documentChunkMapper.findByDocumentId(id);
            documentChunkMapper.deleteByDocumentId(id);
            log.info("删除文档片段: {} 个", chunks.size());
            
            // 删除文档元数据
            documentMetadataMapper.deleteById(id);
            log.info("删除文档元数据: {}", id);
            
            // TODO: 删除向量存储中的相关数据
            // vectorStore.deleteByDocumentId(id);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "文档删除成功");
            response.put("documentId", id);
            response.put("filename", metadata.getFilename());
            response.put("deletedChunks", chunks.size());
            
            log.info("文档删除成功: {} ({}), 删除 {} 个片段", metadata.getFilename(), id, chunks.size());
            
            return ResponseEntity.ok(response);
            
        } catch (RAGException e) {
            log.warn("删除文档失败: {} - {}", id, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("删除文档异常: {} - {}", id, e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "删除文档失败: " + e.getMessage());
        }
    }
    
    /**
     * 批量删除文档
     * 
     * @param ids 文档ID列表
     * @return 批量删除结果
     */
    @DeleteMapping("/batch")
    public ResponseEntity<Map<String, Object>> batchDeleteDocuments(@RequestBody List<String> ids) {
        log.info("批量删除文档: {}", ids);
        
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", "文档ID列表不能为空"
            ));
        }
        
        List<Map<String, Object>> results = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;
        
        for (String id : ids) {
            Map<String, Object> result = new HashMap<>();
            result.put("documentId", id);
            
            try {
                // 检查文档是否存在
                DocumentMetadata metadata = documentMetadataMapper.findById(id);
                if (metadata == null) {
                    result.put("success", false);
                    result.put("message", "文档不存在");
                    failureCount++;
                } else {
                    // 删除文档片段和元数据
                    List<DocumentChunk> chunks = documentChunkMapper.findByDocumentId(id);
                    documentChunkMapper.deleteByDocumentId(id);
                    documentMetadataMapper.deleteById(id);
                    
                    result.put("success", true);
                    result.put("message", "删除成功");
                    result.put("filename", metadata.getFilename());
                    result.put("deletedChunks", chunks.size());
                    successCount++;
                }
            } catch (Exception e) {
                log.error("删除文档失败: {} - {}", id, e.getMessage());
                result.put("success", false);
                result.put("message", "删除失败: " + e.getMessage());
                failureCount++;
            }
            
            results.add(result);
        }
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", successCount > 0);
        response.put("totalDocuments", ids.size());
        response.put("successCount", successCount);
        response.put("failureCount", failureCount);
        response.put("results", results);
        response.put("message", String.format("批量删除完成: 成功 %d 个，失败 %d 个", successCount, failureCount));
        
        log.info("批量删除文档完成: 总数 {}, 成功 {}, 失败 {}", ids.size(), successCount, failureCount);
        
        return ResponseEntity.ok(response);
    }
    
    /**
     * 获取系统统计信息
     * 
     * @return 系统统计信息
     */
    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> getStatistics() {
        log.info("获取系统统计信息");
        
        try {
            Map<String, Object> statistics = new HashMap<>();
            
            // 文档统计
            Map<String, Long> documentStats = new HashMap<>();
            documentStats.put("total", documentMetadataMapper.countAll());
            documentStats.put("completed", documentMetadataMapper.countByStatus(ProcessingStatus.COMPLETED));
            documentStats.put("processing", documentMetadataMapper.countByStatus(ProcessingStatus.PARSING) +
                                          documentMetadataMapper.countByStatus(ProcessingStatus.CHUNKING) +
                                          documentMetadataMapper.countByStatus(ProcessingStatus.VECTORIZING));
            documentStats.put("failed", documentMetadataMapper.countByStatus(ProcessingStatus.FAILED));
            documentStats.put("uploaded", documentMetadataMapper.countByStatus(ProcessingStatus.UPLOADED));
            statistics.put("documents", documentStats);
            
            // 系统配置信息
            Map<String, Object> systemConfig = new HashMap<>();
            systemConfig.put("supportedFileTypes", fileValidationService.getSupportedFileTypes());
            systemConfig.put("maxFileSize", fileValidationService.getMaxFileSize());
            systemConfig.put("maxFileSizeFormatted", formatFileSize(fileValidationService.getMaxFileSize()));
            statistics.put("systemConfig", systemConfig);
            
            // 去重统计（如果可用）
            try {
                var deduplicationStats = documentProcessingService.getDeduplicationStatistics();
                statistics.put("deduplication", Map.of(
                    "totalDocuments", deduplicationStats.getTotalDocuments(),
                    "duplicateDocuments", deduplicationStats.getDuplicateDocuments(),
                    "duplicationRate", deduplicationStats.getDuplicationRate()
                ));
            } catch (Exception e) {
                log.debug("获取去重统计失败: {}", e.getMessage());
            }
            
            return ResponseEntity.ok(statistics);
            
        } catch (Exception e) {
            log.error("获取统计信息异常: {}", e.getMessage(), e);
            throw new RAGException(ErrorCode.DATABASE_ERROR, "获取统计信息失败: " + e.getMessage());
        }
    }
    
    /**
     * 格式化文件大小
     */
    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
    }
}