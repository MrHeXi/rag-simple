package com.rag.knowledgebase.exception;

import com.rag.knowledgebase.config.ErrorHandlingConfiguration;
import com.rag.knowledgebase.model.ErrorResponse;
import com.rag.knowledgebase.model.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * 全局异常处理器
 * 
 * 统一处理系统中的各种异常，提供用户友好的错误响应。
 */
@Slf4j
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final ErrorHandlingConfiguration errorConfig;

    /**
     * 处理RAG系统异常
     * 
     * @param ex RAG异常
     * @param request Web请求
     * @return 错误响应
     */
    @ExceptionHandler(RAGException.class)
    public ResponseEntity<ErrorResponse> handleRAGException(RAGException ex, WebRequest request) {
        log.error("RAG系统异常: {} - {}", ex.getErrorCode().getCode(), ex.getUserMessage(), ex);
        
        ErrorResponse errorResponse = buildErrorResponse(
            ex.getErrorCode().getCode(),
            ex.getUserMessage(),
            getRequestPath(request),
            getRequestMethod(request),
            ex
        );
        
        HttpStatus status = mapErrorCodeToHttpStatus(ex.getErrorCode());
        return ResponseEntity.status(status).body(errorResponse);
    }
    
    /**
     * 处理文件上传大小超限异常
     * 
     * @param ex 文件大小超限异常
     * @param request Web请求
     * @return 错误响应
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, WebRequest request) {
        log.error("文件上传大小超限: {}", ex.getMessage());
        
        ErrorResponse errorResponse = buildErrorResponse(
            ErrorCode.FILE_SIZE_EXCEEDED.getCode(),
            ErrorCode.FILE_SIZE_EXCEEDED.getMessage(),
            getRequestPath(request),
            getRequestMethod(request),
            ex
        );
        errorResponse.setDetails("上传文件大小超出系统限制，请选择较小的文件");
        
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(errorResponse);
    }
    
    /**
     * 处理非法参数异常
     * 
     * @param ex 非法参数异常
     * @param request Web请求
     * @return 错误响应
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(
            IllegalArgumentException ex, WebRequest request) {
        log.error("非法参数异常: {}", ex.getMessage());
        
        ErrorResponse errorResponse = buildErrorResponse(
            "INVALID_PARAMETER",
            "请求参数无效",
            getRequestPath(request),
            getRequestMethod(request),
            ex
        );
        
        if (errorConfig.isShowTechnicalDetails()) {
            errorResponse.setDetails(ex.getMessage());
        } else {
            errorResponse.setDetails("请检查请求参数是否正确");
        }
        
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse);
    }
    
    /**
     * 处理空指针异常
     * 
     * @param ex 空指针异常
     * @param request Web请求
     * @return 错误响应
     */
    @ExceptionHandler(NullPointerException.class)
    public ResponseEntity<ErrorResponse> handleNullPointerException(
            NullPointerException ex, WebRequest request) {
        log.error("空指针异常: {}", ex.getMessage(), ex);
        
        ErrorResponse errorResponse = buildErrorResponse(
            "NULL_POINTER_ERROR",
            "系统内部错误",
            getRequestPath(request),
            getRequestMethod(request),
            ex
        );
        errorResponse.setDetails("系统发生内部错误，请联系系统管理员");
        
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
    }
    
    /**
     * 处理运行时异常
     * 
     * @param ex 运行时异常
     * @param request Web请求
     * @return 错误响应
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(
            RuntimeException ex, WebRequest request) {
        log.error("运行时异常: {}", ex.getMessage(), ex);
        
        ErrorResponse errorResponse = buildErrorResponse(
            "RUNTIME_ERROR",
            "系统运行时错误",
            getRequestPath(request),
            getRequestMethod(request),
            ex
        );
        
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
    }
    
    /**
     * 处理通用异常
     * 
     * @param ex 通用异常
     * @param request Web请求
     * @return 错误响应
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, WebRequest request) {
        log.error("未处理的异常: {}", ex.getMessage(), ex);
        
        ErrorResponse errorResponse = buildErrorResponse(
            ErrorCode.UNKNOWN_ERROR.getCode(),
            ErrorCode.UNKNOWN_ERROR.getMessage(),
            getRequestPath(request),
            getRequestMethod(request),
            ex
        );
        errorResponse.setDetails("系统发生未知错误，请稍后重试");
        
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
    }
    
    /**
     * 构建错误响应
     * 
     * @param errorCode 错误代码
     * @param message 错误消息
     * @param path 请求路径
     * @param method 请求方法
     * @param ex 异常对象
     * @return 错误响应
     */
    private ErrorResponse buildErrorResponse(String errorCode, String message, 
                                           String path, String method, Throwable ex) {
        ErrorResponse.ErrorResponseBuilder builder = ErrorResponse.builder()
            .errorCode(errorCode)
            .message(truncateMessage(message))
            .timestamp(System.currentTimeMillis())
            .path(path)
            .method(method);
        
        // 根据配置决定是否包含技术详情
        if (errorConfig.isIncludeExceptionClass() && ex != null) {
            builder.details("异常类型: " + ex.getClass().getSimpleName());
        }
        
        // 开发环境可以包含堆栈信息
        if (errorConfig.isIncludeStackTrace() && ex != null) {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            ex.printStackTrace(pw);
            builder.details(sw.toString());
        }
        
        return builder.build();
    }
    
    /**
     * 截断过长的错误消息
     * 
     * @param message 原始消息
     * @return 截断后的消息
     */
    private String truncateMessage(String message) {
        if (message == null) {
            return "未知错误";
        }
        
        if (message.length() > errorConfig.getMaxErrorMessageLength()) {
            return message.substring(0, errorConfig.getMaxErrorMessageLength()) + "...";
        }
        
        return message;
    }
    
    /**
     * 获取请求路径
     * 
     * @param request Web请求
     * @return 请求路径
     */
    private String getRequestPath(WebRequest request) {
        try {
            return request.getDescription(false).replace("uri=", "");
        } catch (Exception e) {
            return "unknown";
        }
    }
    
    /**
     * 获取请求方法
     * 
     * @param request Web请求
     * @return 请求方法
     */
    private String getRequestMethod(WebRequest request) {
        try {
            return request.getHeader("X-HTTP-Method-Override");
        } catch (Exception e) {
            return "unknown";
        }
    }
    
    /**
     * 将错误代码映射到HTTP状态码
     * 
     * @param errorCode 错误代码
     * @return HTTP状态码
     */
    private HttpStatus mapErrorCodeToHttpStatus(ErrorCode errorCode) {
        switch (errorCode) {
            case INVALID_FILE_FORMAT:
            case FILE_SIZE_EXCEEDED:
            case EMPTY_DOCUMENT:
            case FILE_VALIDATION_FAILED:
                return HttpStatus.BAD_REQUEST;
            case DOCUMENT_PARSING_FAILED:
            case VECTORIZATION_FAILED:
            case RETRIEVAL_FAILED:
                return HttpStatus.UNPROCESSABLE_ENTITY;
            case LLM_UNAVAILABLE:
            case OLLAMA_SERVICE_UNAVAILABLE:
            case VECTOR_DB_CONNECTION_FAILED:
            case NETWORK_ERROR:
                return HttpStatus.SERVICE_UNAVAILABLE;
            case RESOURCE_NOT_FOUND:
                return HttpStatus.NOT_FOUND;
            case PERMISSION_DENIED:
                return HttpStatus.FORBIDDEN;
            case REQUEST_TIMEOUT:
                return HttpStatus.REQUEST_TIMEOUT;
            case STORAGE_ERROR:
            case DATABASE_ERROR:
            case CONFIGURATION_ERROR:
            case FILE_READ_ERROR:
            case UNKNOWN_ERROR:
            default:
                return HttpStatus.INTERNAL_SERVER_ERROR;
        }
    }
}