package com.rag.knowledgebase.util;

import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.experimental.UtilityClass;

/**
 * 验证工具类
 * 
 * 提供常用的验证方法，用于参数校验和业务逻辑验证。
 */
@UtilityClass
public class ValidationUtils {
    
    /**
     * 验证字符串不为空
     * 
     * @param value 待验证的字符串
     * @param fieldName 字段名称
     * @throws RAGException 如果字符串为空
     */
    public static void requireNonEmpty(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, 
                String.format("%s不能为空", fieldName));
        }
    }
    
    /**
     * 验证对象不为空
     * 
     * @param object 待验证的对象
     * @param fieldName 字段名称
     * @throws RAGException 如果对象为空
     */
    public static void requireNonNull(Object object, String fieldName) {
        if (object == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, 
                String.format("%s不能为空", fieldName));
        }
    }
    
    /**
     * 验证数值在指定范围内
     * 
     * @param value 待验证的数值
     * @param min 最小值
     * @param max 最大值
     * @param fieldName 字段名称
     * @throws RAGException 如果数值超出范围
     */
    public static void requireInRange(long value, long min, long max, String fieldName) {
        if (value < min || value > max) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, 
                String.format("%s必须在%d到%d之间，当前值: %d", fieldName, min, max, value));
        }
    }
    
    /**
     * 验证字符串长度在指定范围内
     * 
     * @param value 待验证的字符串
     * @param minLength 最小长度
     * @param maxLength 最大长度
     * @param fieldName 字段名称
     * @throws RAGException 如果长度超出范围
     */
    public static void requireLengthInRange(String value, int minLength, int maxLength, String fieldName) {
        if (value == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, 
                String.format("%s不能为空", fieldName));
        }
        
        int length = value.length();
        if (length < minLength || length > maxLength) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, 
                String.format("%s长度必须在%d到%d之间，当前长度: %d", fieldName, minLength, maxLength, length));
        }
    }
    
    /**
     * 验证字符串匹配指定模式
     * 
     * @param value 待验证的字符串
     * @param pattern 正则表达式模式
     * @param fieldName 字段名称
     * @param errorMessage 错误消息
     * @throws RAGException 如果字符串不匹配模式
     */
    public static void requireMatches(String value, String pattern, String fieldName, String errorMessage) {
        if (value == null || !value.matches(pattern)) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, 
                String.format("%s格式不正确: %s", fieldName, errorMessage));
        }
    }
    
    /**
     * 验证文档ID格式
     * 
     * @param documentId 文档ID
     * @throws RAGException 如果ID格式不正确
     */
    public static void validateDocumentId(String documentId) {
        requireNonEmpty(documentId, "文档ID");
        
        // 文档ID应该是UUID格式或其他特定格式
        if (!documentId.matches("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, "文档ID格式不正确");
        }
    }
    
    /**
     * 验证分页参数
     * 
     * @param page 页码
     * @param size 页大小
     * @throws RAGException 如果分页参数不正确
     */
    public static void validatePagination(int page, int size) {
        if (page < 0) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, "页码不能小于0");
        }
        
        if (size <= 0 || size > 100) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, "页大小必须在1到100之间");
        }
    }
    
    /**
     * 验证查询字符串
     * 
     * @param query 查询字符串
     * @throws RAGException 如果查询字符串不合法
     */
    public static void validateQuery(String query) {
        requireNonEmpty(query, "查询内容");
        requireLengthInRange(query, 1, 1000, "查询内容");
        
        // 检查是否包含潜在的恶意内容
        if (query.matches(".*[<>\"'&].*")) {
            throw new RAGException(ErrorCode.FILE_VALIDATION_FAILED, "查询内容包含非法字符");
        }
    }
}