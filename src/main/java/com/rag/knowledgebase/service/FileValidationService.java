package com.rag.knowledgebase.service;

import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * 文件验证服务
 * 
 * 负责验证上传文件的格式、大小等属性，确保文件符合系统要求。
 */
@Slf4j
@Service
public class FileValidationService {
    
    private final Tika tika = new Tika();
    
    /**
     * 支持的文件类型
     */
    private static final List<String> SUPPORTED_MIME_TYPES = Arrays.asList(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "text/plain"
    );
    
    /**
     * 支持的文件扩展名
     */
    private static final List<String> SUPPORTED_EXTENSIONS = Arrays.asList(
        ".pdf", ".doc", ".docx", ".txt"
    );
    
    /**
     * 最大文件大小（从配置文件读取，默认50MB）
     */
    @Value("${rag.max-file-size:52428800}")
    private long maxFileSize;
    
    /**
     * 最小文件大小（默认1KB）
     */
    @Value("${rag.min-file-size:1024}")
    private long minFileSize;
    
    /**
     * 验证上传的文件
     * 
     * @param file 上传的文件
     * @throws RAGException 如果文件验证失败
     */
    public void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RAGException(ErrorCode.EMPTY_DOCUMENT, "上传的文件为空");
        }
        
        validateFileName(file.getOriginalFilename());
        validateFileSize(file.getSize());
        validateFileType(file);
        validateFileContent(file);
    }
    
    /**
     * 验证文件名
     * 
     * @param filename 文件名
     */
    private void validateFileName(String filename) {
        if (filename == null || filename.trim().isEmpty()) {
            throw new RAGException(ErrorCode.INVALID_FILE_FORMAT, "文件名不能为空");
        }
        
        // 检查文件扩展名
        String extension = getFileExtension(filename);
        if (!SUPPORTED_EXTENSIONS.contains(extension.toLowerCase())) {
            throw new RAGException(ErrorCode.INVALID_FILE_FORMAT, 
                String.format("不支持的文件格式: %s。支持的格式: %s", extension, SUPPORTED_EXTENSIONS));
        }
        
        // 检查文件名长度
        if (filename.length() > 255) {
            throw new RAGException(ErrorCode.INVALID_FILE_FORMAT, "文件名过长，最大支持255个字符");
        }
        
        // 检查文件名中的非法字符
        if (filename.matches(".*[<>:\"/\\\\|?*].*")) {
            throw new RAGException(ErrorCode.INVALID_FILE_FORMAT, "文件名包含非法字符");
        }
    }
    
    /**
     * 验证文件大小
     * 
     * @param fileSize 文件大小
     */
    private void validateFileSize(long fileSize) {
        if (fileSize < minFileSize) {
            throw new RAGException(ErrorCode.EMPTY_DOCUMENT, 
                String.format("文件太小，最小文件大小为 %d 字节", minFileSize));
        }
        
        if (fileSize > maxFileSize) {
            throw new RAGException(ErrorCode.FILE_SIZE_EXCEEDED, 
                String.format("文件大小超出限制，最大支持 %.2f MB", maxFileSize / 1024.0 / 1024.0));
        }
    }
    
    /**
     * 验证文件类型
     * 
     * @param file 上传的文件
     */
    private void validateFileType(MultipartFile file) {
        String contentType = file.getContentType();
        
        // 验证Content-Type
        if (contentType == null || !SUPPORTED_MIME_TYPES.contains(contentType)) {
            log.warn("文件Content-Type验证失败: {}", contentType);
            // 不直接抛出异常，继续使用Tika检测
        }
        
        // 使用Apache Tika检测真实文件类型
        try {
            String detectedType = tika.detect(file.getInputStream(), file.getOriginalFilename());
            if (!SUPPORTED_MIME_TYPES.contains(detectedType)) {
                throw new RAGException(ErrorCode.INVALID_FILE_FORMAT, 
                    String.format("检测到不支持的文件类型: %s。支持的类型: PDF, Word文档, 纯文本", detectedType));
            }
            log.debug("文件类型检测成功: {} -> {}", file.getOriginalFilename(), detectedType);
        } catch (IOException e) {
            log.error("文件类型检测失败: {}", e.getMessage());
            throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, "无法检测文件类型", e);
        }
    }
    
    /**
     * 验证文件内容
     * 
     * @param file 上传的文件
     */
    private void validateFileContent(MultipartFile file) {
        try {
            // 检查文件是否可读
            byte[] header = new byte[Math.min(1024, (int) file.getSize())];
            int bytesRead = file.getInputStream().read(header);
            
            if (bytesRead <= 0) {
                throw new RAGException(ErrorCode.EMPTY_DOCUMENT, "文件内容为空或无法读取");
            }
            
            // 检查是否为二进制文件（PDF、Word等）或文本文件
            if (isPotentiallyCorrupted(header)) {
                throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, "文件可能已损坏或格式不正确");
            }
            
        } catch (IOException e) {
            log.error("文件内容验证失败: {}", e.getMessage());
            throw new RAGException(ErrorCode.DOCUMENT_PARSING_FAILED, "无法读取文件内容", e);
        }
    }
    
    /**
     * 检查文件是否可能已损坏
     * 
     * @param header 文件头部字节
     * @return 是否可能已损坏
     */
    private boolean isPotentiallyCorrupted(byte[] header) {
        if (header.length < 4) {
            return true;
        }
        
        // 检查PDF文件头
        if (header[0] == 0x25 && header[1] == 0x50 && header[2] == 0x44 && header[3] == 0x46) {
            return false; // PDF文件
        }
        
        // 检查Word文档文件头（OLE格式）
        if (header[0] == (byte) 0xD0 && header[1] == (byte) 0xCF && 
            header[2] == 0x11 && header[3] == (byte) 0xE0) {
            return false; // OLE格式文档
        }
        
        // 检查Word文档文件头（ZIP格式，DOCX）
        if (header[0] == 0x50 && header[1] == 0x4B && 
            (header[2] == 0x03 || header[2] == 0x05 || header[2] == 0x07)) {
            return false; // ZIP格式文档
        }
        
        // 检查文本文件（UTF-8 BOM）
        if (header.length >= 3 && header[0] == (byte) 0xEF && 
            header[1] == (byte) 0xBB && header[2] == (byte) 0xBF) {
            return false; // UTF-8 BOM
        }
        
        // 检查是否为纯文本（ASCII范围内的字符）
        boolean isText = true;
        for (int i = 0; i < Math.min(header.length, 512); i++) {
            byte b = header[i];
            if (b < 0x09 || (b > 0x0D && b < 0x20) || b == 0x7F) {
                if (b != 0x00) { // 允许null字节（在某些文档格式中常见）
                    isText = false;
                    break;
                }
            }
        }
        
        return !isText;
    }
    
    /**
     * 获取文件扩展名
     * 
     * @param filename 文件名
     * @return 文件扩展名
     */
    private String getFileExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf("."));
    }
    
    /**
     * 获取支持的文件类型列表
     * 
     * @return 支持的文件类型
     */
    public List<String> getSupportedFileTypes() {
        return SUPPORTED_EXTENSIONS;
    }
    
    /**
     * 获取最大文件大小
     * 
     * @return 最大文件大小（字节）
     */
    public long getMaxFileSize() {
        return maxFileSize;
    }
}