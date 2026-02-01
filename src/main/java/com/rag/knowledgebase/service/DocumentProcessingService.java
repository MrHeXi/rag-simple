package com.rag.knowledgebase.service;

import com.rag.knowledgebase.config.LoggingConfiguration;
import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.mapper.DocumentChunkMapper;
import com.rag.knowledgebase.mapper.DocumentMetadataMapper;
import com.rag.knowledgebase.model.DeduplicationResult;
import com.rag.knowledgebase.model.DocumentChunk;
import com.rag.knowledgebase.model.DocumentMetadata;
import com.rag.knowledgebase.model.ProcessingResult;
import com.rag.knowledgebase.model.enums.ErrorCode;
import com.rag.knowledgebase.model.enums.ProcessingStatus;
import com.rag.knowledgebase.service.chunking.DocumentChunkingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 文档处理服务
 * 
 * 负责PDF文档的解析、验证、文本提取和元数据处理。
 * 使用Apache Tika进行文档解析和内容提取。
 * 集成性能监控和日志记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessingService {
    
    private final DocumentMetadataMapper documentMetadataMapper;
    private final DocumentChunkMapper documentChunkMapper;
    private final DocumentChunkingService documentChunkingService;
    private final FileValidationService fileValidationService;
    private final DocumentDeduplicationService deduplicationService;
    private final RAGMetrics ragMetrics;
    private final Tika tika = new Tika();
    
    /**
     * 批量处理文档，包含去重检测
     * 
     * @param files 待处理的文件列表
     * @return 处理结果列表
     */
    public List<ProcessingResult> processDocuments(List<MultipartFile> files) {
        log.info("开始批量处理文档，文件数量: {}", files.size());
        
        // 1. 批量去重检测
        List<DeduplicationResult> deduplicationResults = deduplicationService.checkDuplicates(files);
        
        List<ProcessingResult> results = new ArrayList<>();
        
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            DeduplicationResult deduplicationResult = deduplicationResults.get(i);
            
            try {
                // 如果去重检测失败，跳过该文件
                if (!deduplicationResult.isSuccess()) {
                    results.add(ProcessingResult.builder()
                        .status(ProcessingStatus.FAILED)
                        .errorMessage("去重检测失败: " + deduplicationResult.getErrorMessage())
                        .startTime(LocalDateTime.now())
                        .endTime(LocalDateTime.now())
                        .build());
                    continue;
                }
                
                // 如果是重复文档，返回已存在的文档信息
                if (deduplicationResult.isDuplicate() && deduplicationResult.getExistingDocument() != null) {
                    DocumentMetadata existingDoc = deduplicationResult.getExistingDocument();
                    results.add(ProcessingResult.builder()
                        .documentId(existingDoc.getId())
                        .status(ProcessingStatus.COMPLETED)
                        .metadata(existingDoc)
                        .chunks(documentChunkMapper.findByDocumentId(existingDoc.getId()))
                        .startTime(LocalDateTime.now())
                        .endTime(LocalDateTime.now())
                        .build());
                    continue;
                }
                
                // 如果在批次内重复，跳过处理
                if (deduplicationResult.isDuplicateInBatch()) {
                    results.add(ProcessingResult.builder()
                        .status(ProcessingStatus.FAILED)
                        .errorMessage("批次内重复文档: " + file.getOriginalFilename())
                        .startTime(LocalDateTime.now())
                        .endTime(LocalDateTime.now())
                        .build());
                    continue;
                }
                
                // 处理非重复文档
                ProcessingResult result = processSingleDocument(file);
                results.add(result);
                
            } catch (Exception e) {
                log.error("批量处理文档失败: {}", file.getOriginalFilename(), e);
                results.add(ProcessingResult.builder()
                    .status(ProcessingStatus.FAILED)
                    .errorMessage(e.getMessage())
                    .startTime(LocalDateTime.now())
                    .endTime(LocalDateTime.now())
                    .build());
            }
        }
        
        log.info("批量文档处理完成，总文件: {}, 成功: {}, 失败: {}", 
            files.size(), 
            results.stream().mapToInt(r -> r.isSuccess() ? 1 : 0).sum(),
            results.stream().mapToInt(r -> r.isSuccess() ? 0 : 1).sum());
        
        return results;
    }
    
    /**
     * 获取去重统计信息
     * 
     * @return 去重统计信息
     */
    public DocumentDeduplicationService.DeduplicationStatistics getDeduplicationStatistics() {
        return deduplicationService.getDeduplicationStatistics();
    }
    
    /**
     * 处理单个文档（内部方法，不进行去重检测）
     * 
     * @param file 上传的文件
     * @return 处理结果
     */
    private ProcessingResult processSingleDocument(MultipartFile file) {
        log.info("开始处理文档: {}", file.getOriginalFilename());
        
        ProcessingResult.ProcessingResultBuilder resultBuilder = ProcessingResult.builder()
            .startTime(LocalDateTime.now());
        
        try {
            // 1. 使用新的文件验证服务验证文件
            fileValidationService.validateFile(file);
            
            // 2. 计算checksum（用于创建元数据）
            String checksum = calculateChecksum(file);
            
            // 3. 创建文档元数据
            DocumentMetadata metadata = createDocumentMetadata(file, checksum);
            documentMetadataMapper.insert(metadata);
            
            // 4. 解析文档内容
            updateProcessingStatus(metadata.getId(), ProcessingStatus.PARSING);
            String content = extractTextContent(file);
            
            if (content == null || content.trim().isEmpty()) {
                throw new RAGException(ErrorCode.EMPTY_DOCUMENT, "文档内容为空");
            }
            
            // 5. 提取文档标题和摘要
            extractDocumentMetadata(metadata, content, file);
            
            // 6. 文档切片
            updateProcessingStatus(metadata.getId(), ProcessingStatus.CHUNKING);
            List<DocumentChunk> chunks = documentChunkingService.chunkDocument(content, metadata);
            
            // 7. 保存文档片段
            for (DocumentChunk chunk : chunks) {
                documentChunkMapper.insert(chunk);
            }
            
            // 8. 更新元数据
            metadata.setTotalChunks(chunks.size());
            metadata.setProcessingEndTime(LocalDateTime.now());
            updateProcessingStatus(metadata.getId(), ProcessingStatus.COMPLETED);
            
            log.info("文档处理完成: {}, 生成 {} 个片段", file.getOriginalFilename(), chunks.size());
            
            return resultBuilder
                .documentId(metadata.getId())
                .status(ProcessingStatus.COMPLETED)
                .metadata(metadata)
                .chunks(chunks)
                .endTime(LocalDateTime.now())
                .totalCharacters(content.length())
                .chunkCount(chunks.size())
                .build();
                
        } catch (Exception e) {
            log.error("文档处理失败: {}", file.getOriginalFilename(), e);
            
            String documentId = resultBuilder.build().getDocumentId();
            if (documentId != null) {
                updateProcessingStatus(documentId, ProcessingStatus.FAILED, e.getMessage());
            }
            
            return resultBuilder
                .status(ProcessingStatus.FAILED)
                .errorMessage(e.getMessage())
                .endTime(LocalDateTime.now())
                .build();
        }
    }
    
    /**
     * 处理上传的文档
     * 
     * @param file 上传的文件
     * @return 处理结果
     */
    @Transactional
    public ProcessingResult processDocument(MultipartFile file) {
        long startTime = System.currentTimeMillis();
        log.info("开始处理文档: {}", file.getOriginalFilename());
        
        // 增加活跃文档处理计数
        ragMetrics.incrementActiveDocumentProcessing();
        
        ProcessingResult.ProcessingResultBuilder resultBuilder = ProcessingResult.builder()
            .startTime(LocalDateTime.now());
        
        try {
            // 1. 使用新的文件验证服务验证文件
            fileValidationService.validateFile(file);
            
            // 2. 使用增强的去重检测服务
            DeduplicationResult deduplicationResult = deduplicationService.checkDuplicate(file);
            if (deduplicationResult != null && deduplicationResult.isDuplicate() && deduplicationResult.getExistingDocument() != null) {
                DocumentMetadata existingDoc = deduplicationResult.getExistingDocument();
                log.info("发现重复文档: {}, 已存在ID: {}, 校验和: {}", 
                    file.getOriginalFilename(), existingDoc.getId(), deduplicationResult.getChecksum());
                
                // 记录重复文档处理
                long duration = System.currentTimeMillis() - startTime;
                LoggingConfiguration.logBusinessOperation("DOCUMENT_DUPLICATE_DETECTED", "SUCCESS",
                    "filename", file.getOriginalFilename(),
                    "existingId", existingDoc.getId(),
                    "duration", duration);
                
                ragMetrics.decrementActiveDocumentProcessing();
                
                return resultBuilder
                    .documentId(existingDoc.getId())
                    .status(ProcessingStatus.COMPLETED)
                    .metadata(existingDoc)
                    .chunks(documentChunkMapper.findByDocumentId(existingDoc.getId()))
                    .endTime(LocalDateTime.now())
                    .build();
            }
            
            // 3. 创建文档元数据
            DocumentMetadata metadata = createDocumentMetadata(file, deduplicationResult.getChecksum());
            documentMetadataMapper.insert(metadata);
            
            // 4. 解析文档内容
            updateProcessingStatus(metadata.getId(), ProcessingStatus.PARSING);
            String content = extractTextContent(file);
            
            if (content == null || content.trim().isEmpty()) {
                throw new RAGException(ErrorCode.EMPTY_DOCUMENT, "文档内容为空");
            }
            
            // 5. 提取文档标题和摘要
            extractDocumentMetadata(metadata, content, file);
            
            // 6. 文档切片
            updateProcessingStatus(metadata.getId(), ProcessingStatus.CHUNKING);
            List<DocumentChunk> chunks = documentChunkingService.chunkDocument(content, metadata);
            
            // 7. 保存文档片段
            for (DocumentChunk chunk : chunks) {
                documentChunkMapper.insert(chunk);
            }
            
            // 8. 更新元数据
            metadata.setTotalChunks(chunks.size());
            metadata.setProcessingEndTime(LocalDateTime.now());
            updateProcessingStatus(metadata.getId(), ProcessingStatus.COMPLETED);
            
            // 记录成功处理指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.recordDocumentProcessingTime(Duration.ofMillis(duration));
            ragMetrics.incrementDocumentProcessed();
            ragMetrics.decrementActiveDocumentProcessing();
            
            // 记录业务操作日志
            LoggingConfiguration.logBusinessOperation("DOCUMENT_PROCESSED", "SUCCESS",
                "filename", file.getOriginalFilename(),
                "documentId", metadata.getId(),
                "chunks", chunks.size(),
                "characters", content.length(),
                "duration", duration);
            
            // 记录性能日志
            LoggingConfiguration.logPerformance("DOCUMENT_PROCESSING", duration,
                "filename", file.getOriginalFilename(),
                "fileSize", file.getSize(),
                "chunks", chunks.size(),
                "characters", content.length());
            
            log.info("文档处理完成: {}, 生成 {} 个片段", file.getOriginalFilename(), chunks.size());
            
            return resultBuilder
                .documentId(metadata.getId())
                .status(ProcessingStatus.COMPLETED)
                .metadata(metadata)
                .chunks(chunks)
                .endTime(LocalDateTime.now())
                .totalCharacters(content.length())
                .chunkCount(chunks.size())
                .build();
                
        } catch (Exception e) {
            log.error("文档处理失败: {}", file.getOriginalFilename(), e);
            
            // 记录失败指标
            long duration = System.currentTimeMillis() - startTime;
            ragMetrics.incrementDocumentFailed();
            ragMetrics.decrementActiveDocumentProcessing();
            ragMetrics.incrementErrorCount("DOCUMENT_PROCESSING_FAILED", "DocumentProcessingService");
            
            // 记录业务操作日志
            LoggingConfiguration.logBusinessOperation("DOCUMENT_PROCESSED", "FAILED",
                "filename", file.getOriginalFilename(),
                "error", e.getMessage(),
                "duration", duration);
            
            String documentId = resultBuilder.build().getDocumentId();
            if (documentId != null) {
                updateProcessingStatus(documentId, ProcessingStatus.FAILED, e.getMessage());
            }
            
            return resultBuilder
                .status(ProcessingStatus.FAILED)
                .errorMessage(e.getMessage())
                .endTime(LocalDateTime.now())
                .build();
        }
    }
    
    /**
     * 计算文件SHA-256校验和
     */
    private String calculateChecksum(MultipartFile file) {
        try {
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
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, "计算文件校验和失败: " + e.getMessage());
        }
    }
    
    /**
     * 创建文档元数据
     */
    private DocumentMetadata createDocumentMetadata(MultipartFile file, String checksum) {
        return DocumentMetadata.builder()
            .id(UUID.randomUUID().toString())
            .filename(file.getOriginalFilename())
            .contentType(file.getContentType())
            .fileSize(file.getSize())
            .uploadTime(LocalDateTime.now())
            .processingStartTime(LocalDateTime.now())
            .status(ProcessingStatus.UPLOADED)
            .checksum(checksum)
            .build();
    }
    
    /**
     * 使用Apache Tika提取文本内容
     */
    private String extractTextContent(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            // 使用Tika的AutoDetectParser进行文档解析
            AutoDetectParser parser = new AutoDetectParser();
            BodyContentHandler handler = new BodyContentHandler(-1); // 不限制内容长度
            Metadata metadata = new Metadata();
            ParseContext context = new ParseContext();
            
            parser.parse(inputStream, handler, metadata, context);
            
            String content = handler.toString();
            log.debug("提取文本内容长度: {} 字符", content.length());
            
            return content;
            
        } catch (IOException | SAXException | TikaException e) {
            throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, 
                "文档解析失败: " + e.getMessage());
        }
    }
    
    /**
     * 提取文档元数据（标题、摘要等）
     */
    private void extractDocumentMetadata(DocumentMetadata docMetadata, String content, MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            AutoDetectParser parser = new AutoDetectParser();
            BodyContentHandler handler = new BodyContentHandler(-1);
            Metadata tikaMetadata = new Metadata();
            ParseContext context = new ParseContext();
            
            parser.parse(inputStream, handler, tikaMetadata, context);
            
            // 提取标题
            String title = tikaMetadata.get("title");
            if (title == null || title.trim().isEmpty()) {
                // 如果没有标题，使用文件名（去掉扩展名）
                title = file.getOriginalFilename();
                if (title != null && title.contains(".")) {
                    title = title.substring(0, title.lastIndexOf("."));
                }
            }
            docMetadata.setTitle(title);
            
            // 生成摘要（取前200个字符）
            String summary = content.length() > 200 ? content.substring(0, 200) + "..." : content;
            docMetadata.setSummary(summary);
            
            log.debug("提取文档元数据 - 标题: {}, 摘要长度: {}", title, summary.length());
            
        } catch (IOException | SAXException | TikaException e) {
            log.warn("提取文档元数据失败，使用默认值: {}", e.getMessage());
            // 使用默认值
            docMetadata.setTitle(file.getOriginalFilename());
            docMetadata.setSummary(content.length() > 200 ? content.substring(0, 200) + "..." : content);
        }
    }
    
    /**
     * 文档切片处理（委托给DocumentChunkingService）
     * 
     * @param content 文档内容
     * @param metadata 文档元数据
     * @return 文档片段列表
     */
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata) {
        return documentChunkingService.chunkDocument(content, metadata);
    }
    
    /**
     * 使用指定策略进行文档切片
     * 
     * @param content 文档内容
     * @param metadata 文档元数据
     * @param strategyName 切片策略名称
     * @param chunkSize 切片大小
     * @param overlap 重叠大小
     * @return 文档片段列表
     */
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata, 
                                           String strategyName, Integer chunkSize, Integer overlap) {
        return documentChunkingService.chunkDocument(content, metadata, strategyName, chunkSize, overlap);
    }
    
    /**
     * 更新处理状态
     */
    private void updateProcessingStatus(String documentId, ProcessingStatus status) {
        updateProcessingStatus(documentId, status, null);
    }
    
    /**
     * 更新处理状态和错误信息
     */
    private void updateProcessingStatus(String documentId, ProcessingStatus status, String errorMessage) {
        try {
            documentMetadataMapper.updateStatus(documentId, status);
            if (errorMessage != null) {
                // 这里可以添加更新错误信息的逻辑
                log.error("文档 {} 处理失败: {}", documentId, errorMessage);
            }
            log.debug("更新文档 {} 状态为: {}", documentId, status.getDescription());
        } catch (Exception e) {
            log.error("更新文档状态失败: {}", e.getMessage());
        }
    }
    
    /**
     * 保存文档元数据
     */
    public void saveDocumentMetadata(DocumentMetadata metadata) {
        try {
            documentMetadataMapper.insert(metadata);
            log.info("保存文档元数据: {}", metadata.getId());
        } catch (Exception e) {
            throw new RAGException(ErrorCode.STORAGE_ERROR, "保存文档元数据失败: " + e.getMessage());
        }
    }
    
    /**
     * 根据ID获取文档元数据
     */
    public DocumentMetadata getDocumentMetadata(String documentId) {
        DocumentMetadata metadata = documentMetadataMapper.findById(documentId);
        if (metadata == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在: " + documentId);
        }
        return metadata;
    }
    
    /**
     * 根据文档ID获取所有文档片段
     */
    public List<DocumentChunk> getDocumentChunks(String documentId) {
        return documentChunkMapper.findByDocumentId(documentId);
    }
}