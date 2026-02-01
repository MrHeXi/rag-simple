package com.rag.knowledgebase.controller;

import com.rag.knowledgebase.exception.RAGException;
import com.rag.knowledgebase.model.ChatRequest;
import com.rag.knowledgebase.model.ChatResponse;
import com.rag.knowledgebase.model.Citation;
import com.rag.knowledgebase.model.RetrievalResult;
import com.rag.knowledgebase.model.enums.ErrorCode;
import com.rag.knowledgebase.model.enums.ResponseType;
import com.rag.knowledgebase.service.QuestionAnsweringService;
import com.rag.knowledgebase.service.RetrievalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 聊天控制器
 * 
 * 处理问答请求，支持WebSocket流式回答输出和会话管理。
 * 实现实时的问答交互和状态维护功能。
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class ChatController {
    
    private final QuestionAnsweringService questionAnsweringService;
    private final RetrievalService retrievalService;
    private final SimpMessagingTemplate messagingTemplate;
    
    // 会话管理
    private final Map<String, ChatSession> activeSessions = new ConcurrentHashMap<>();
    
    /**
     * 处理WebSocket问答请求
     * 
     * @param request 聊天请求
     * @return 流式聊天响应
     */
    @MessageMapping("/chat/ask")
    public void askQuestion(ChatRequest request) {
        log.info("接收到WebSocket问答请求: sessionId={}, question={}", 
                request.getSessionId(), request.getQuestion());
        
        processQuestionStreaming(request)
                .doOnError(error -> {
                    log.error("WebSocket问答处理异常: {}", error.getMessage(), error);
                    // 发送错误到对应的topic
                    messagingTemplate.convertAndSend("/topic/chat/error", createErrorResponse(request, error));
                })
                .subscribe(
                    response -> {
                        // 根据响应类型发送到不同的topic
                        switch (response.getType()) {
                            case PARTIAL:
                                messagingTemplate.convertAndSend("/topic/chat/stream", response);
                                break;
                            case COMPLETE:
                                messagingTemplate.convertAndSend("/topic/chat/complete", response);
                                break;
                            case STATUS:
                                messagingTemplate.convertAndSend("/topic/chat/response", response);
                                break;
                            case ERROR:
                                messagingTemplate.convertAndSend("/topic/chat/error", response);
                                break;
                        }
                    },
                    error -> {
                        log.error("WebSocket响应发送异常: {}", error.getMessage(), error);
                        messagingTemplate.convertAndSend("/topic/chat/error", createErrorResponse(request, error));
                    }
                );
    }
    
    /**
     * 处理用户特定的问答请求
     * 
     * @param request 聊天请求
     */
    @MessageMapping("/chat/ask-private")
    public void askQuestionPrivate(ChatRequest request) {
        log.info("接收到私有WebSocket问答请求: sessionId={}, userId={}, question={}", 
                request.getSessionId(), request.getUserId(), request.getQuestion());
        
        String userDestination = "/user/" + request.getUserId() + "/queue/chat";
        
        processQuestionStreaming(request)
                .doOnError(error -> {
                    log.error("私有WebSocket问答处理异常: {}", error.getMessage(), error);
                    messagingTemplate.convertAndSendToUser(request.getUserId(), "/queue/chat/error", createErrorResponse(request, error));
                })
                .subscribe(
                    response -> {
                        // 发送到用户特定的队列
                        messagingTemplate.convertAndSendToUser(request.getUserId(), "/queue/chat", response);
                    },
                    error -> {
                        log.error("私有WebSocket响应发送异常: {}", error.getMessage(), error);
                        messagingTemplate.convertAndSendToUser(request.getUserId(), "/queue/chat/error", createErrorResponse(request, error));
                    }
                );
    }
    
    /**
     * REST API问答接口（非流式）
     * 
     * @param request 聊天请求
     * @return 完整的聊天响应
     */
    @PostMapping("/api/chat/ask")
    @ResponseBody
    public ChatResponse askQuestionRest(@RequestBody ChatRequest request) {
        log.info("接收到REST问答请求: sessionId={}, question={}", 
                request.getSessionId(), request.getQuestion());
        
        try {
            return processQuestionComplete(request);
        } catch (Exception e) {
            log.error("REST问答处理异常: {}", e.getMessage(), e);
            return createErrorResponse(request, e);
        }
    }
    
    /**
     * 获取会话信息
     * 
     * @param sessionId 会话ID
     * @return 会话信息
     */
    @GetMapping("/api/chat/sessions/{sessionId}")
    @ResponseBody
    public Map<String, Object> getSession(@PathVariable String sessionId) {
        log.info("获取会话信息: {}", sessionId);
        
        ChatSession session = activeSessions.get(sessionId);
        if (session == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "会话不存在: " + sessionId);
        }
        
        Map<String, Object> sessionInfo = new HashMap<>();
        sessionInfo.put("sessionId", session.getSessionId());
        sessionInfo.put("userId", session.getUserId());
        sessionInfo.put("createdAt", session.getCreatedAt());
        sessionInfo.put("lastActiveAt", session.getLastActiveAt());
        sessionInfo.put("messageCount", session.getMessageCount());
        sessionInfo.put("status", session.getStatus());
        
        return sessionInfo;
    }
    
    /**
     * 获取活跃会话列表
     * 
     * @return 活跃会话列表
     */
    @GetMapping("/api/chat/sessions")
    @ResponseBody
    public Map<String, Object> getActiveSessions() {
        log.info("获取活跃会话列表，当前活跃会话数: {}", activeSessions.size());
        
        Map<String, Object> response = new HashMap<>();
        response.put("totalSessions", activeSessions.size());
        response.put("sessions", activeSessions.values().stream()
                .map(session -> {
                    Map<String, Object> sessionInfo = new HashMap<>();
                    sessionInfo.put("sessionId", session.getSessionId());
                    sessionInfo.put("userId", session.getUserId());
                    sessionInfo.put("createdAt", session.getCreatedAt());
                    sessionInfo.put("lastActiveAt", session.getLastActiveAt());
                    sessionInfo.put("messageCount", session.getMessageCount());
                    sessionInfo.put("status", session.getStatus());
                    return sessionInfo;
                })
                .toList());
        
        return response;
    }
    
    /**
     * 删除会话
     * 
     * @param sessionId 会话ID
     * @return 删除结果
     */
    @DeleteMapping("/api/chat/sessions/{sessionId}")
    @ResponseBody
    public Map<String, Object> deleteSession(@PathVariable String sessionId) {
        log.info("删除会话: {}", sessionId);
        
        ChatSession removedSession = activeSessions.remove(sessionId);
        if (removedSession == null) {
            throw new RAGException(ErrorCode.RESOURCE_NOT_FOUND, "会话不存在: " + sessionId);
        }
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "会话删除成功");
        response.put("sessionId", sessionId);
        
        return response;
    }
    
    /**
     * 清理所有会话
     * 
     * @return 清理结果
     */
    @DeleteMapping("/api/chat/sessions")
    @ResponseBody
    public Map<String, Object> clearAllSessions() {
        log.info("清理所有会话，当前会话数: {}", activeSessions.size());
        
        int clearedCount = activeSessions.size();
        activeSessions.clear();
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "所有会话已清理");
        response.put("clearedCount", clearedCount);
        
        return response;
    }
    
    /**
     * 获取聊天统计信息
     * 
     * @return 统计信息
     */
    @GetMapping("/api/chat/statistics")
    @ResponseBody
    public Map<String, Object> getChatStatistics() {
        log.info("获取聊天统计信息");
        
        Map<String, Object> stats = new HashMap<>();
        
        // 会话统计
        stats.put("activeSessions", activeSessions.size());
        stats.put("totalMessages", activeSessions.values().stream()
                .mapToInt(ChatSession::getMessageCount)
                .sum());
        
        // 系统状态
        stats.put("retrievalServiceHealthy", retrievalService.isHealthy());
        stats.put("retrievalStats", retrievalService.getRetrievalStats());
        
        return stats;
    }
    
    /**
     * 流式处理问答请求
     */
    private Flux<ChatResponse> processQuestionStreaming(ChatRequest request) {
        return Flux.create(sink -> {
            try {
                // 验证请求
                validateRequest(request);
                
                // 管理会话
                ChatSession session = getOrCreateSession(request);
                
                long startTime = System.currentTimeMillis();
                
                // 发送状态更新：开始检索
                sink.next(createStatusResponse(request, "开始检索相关文档..."));
                
                // 检索相关文档
                List<RetrievalResult> retrievalResults = retrievalService.retrieveRelevantChunks(
                        request.getQuestion(), 
                        request.getMaxResults() != null ? request.getMaxResults() : 5
                );
                
                // 发送状态更新：检索完成
                sink.next(createStatusResponse(request, 
                        String.format("检索完成，找到 %d 个相关文档片段", retrievalResults.size())));
                
                if (retrievalResults.isEmpty()) {
                    // 没有找到相关文档
                    ChatResponse response = ChatResponse.builder()
                            .sessionId(request.getSessionId())
                            .answer("抱歉，我没有找到与您的问题相关的文档内容。请尝试使用不同的关键词重新提问。")
                            .type(ResponseType.COMPLETE)
                            .timestamp(LocalDateTime.now())
                            .retrievedDocuments(0)
                            .processingTime(System.currentTimeMillis() - startTime)
                            .citations(Collections.emptyList())
                            .build();
                    
                    sink.next(response);
                    session.incrementMessageCount();
                    sink.complete();
                    return;
                }
                
                // 构建上下文
                String context = retrievalService.buildContext(retrievalResults);
                
                // 发送状态更新：开始生成回答
                sink.next(createStatusResponse(request, "开始生成回答..."));
                
                // 生成流式回答
                StringBuilder answerBuilder = new StringBuilder();
                questionAnsweringService.generateAnswer(request.getQuestion(), context)
                        .doOnNext(answerPart -> {
                            answerBuilder.append(answerPart);
                            
                            // 发送部分回答
                            ChatResponse partialResponse = ChatResponse.builder()
                                    .sessionId(request.getSessionId())
                                    .answer(answerPart)
                                    .type(ResponseType.PARTIAL)
                                    .timestamp(LocalDateTime.now())
                                    .build();
                            
                            sink.next(partialResponse);
                        })
                        .doOnComplete(() -> {
                            try {
                                // 提取引用信息
                                String completeAnswer = answerBuilder.toString();
                                List<Citation> citations = questionAnsweringService.extractCitations(
                                        completeAnswer, retrievalResults);
                                
                                // 发送完整回答
                                ChatResponse completeResponse = ChatResponse.builder()
                                        .sessionId(request.getSessionId())
                                        .answer(completeAnswer)
                                        .citations(citations)
                                        .type(ResponseType.COMPLETE)
                                        .timestamp(LocalDateTime.now())
                                        .retrievedDocuments(retrievalResults.size())
                                        .processingTime(System.currentTimeMillis() - startTime)
                                        .build();
                                
                                sink.next(completeResponse);
                                session.incrementMessageCount();
                                sink.complete();
                                
                            } catch (Exception e) {
                                log.error("处理完整回答时发生异常", e);
                                sink.error(e);
                            }
                        })
                        .doOnError(sink::error)
                        .subscribe();
                
            } catch (Exception e) {
                log.error("流式问答处理异常", e);
                sink.error(e);
            }
        });
    }
    
    /**
     * 完整处理问答请求（非流式）
     */
    private ChatResponse processQuestionComplete(ChatRequest request) {
        // 验证请求
        validateRequest(request);
        
        // 管理会话
        ChatSession session = getOrCreateSession(request);
        
        long startTime = System.currentTimeMillis();
        
        try {
            // 检索相关文档
            List<RetrievalResult> retrievalResults = retrievalService.retrieveRelevantChunks(
                    request.getQuestion(), 
                    request.getMaxResults() != null ? request.getMaxResults() : 5
            );
            
            if (retrievalResults.isEmpty()) {
                // 没有找到相关文档
                session.incrementMessageCount();
                return ChatResponse.builder()
                        .sessionId(request.getSessionId())
                        .answer("抱歉，我没有找到与您的问题相关的文档内容。请尝试使用不同的关键词重新提问。")
                        .type(ResponseType.COMPLETE)
                        .timestamp(LocalDateTime.now())
                        .retrievedDocuments(0)
                        .processingTime(System.currentTimeMillis() - startTime)
                        .citations(Collections.emptyList())
                        .build();
            }
            
            // 构建上下文
            String context = retrievalService.buildContext(retrievalResults);
            
            // 生成完整回答
            StringBuilder answerBuilder = new StringBuilder();
            questionAnsweringService.generateAnswer(request.getQuestion(), context)
                    .doOnNext(answerBuilder::append)
                    .blockLast(); // 等待完整回答
            
            String completeAnswer = answerBuilder.toString();
            
            // 提取引用信息
            List<Citation> citations = questionAnsweringService.extractCitations(
                    completeAnswer, retrievalResults);
            
            session.incrementMessageCount();
            
            return ChatResponse.builder()
                    .sessionId(request.getSessionId())
                    .answer(completeAnswer)
                    .citations(citations)
                    .type(ResponseType.COMPLETE)
                    .timestamp(LocalDateTime.now())
                    .retrievedDocuments(retrievalResults.size())
                    .processingTime(System.currentTimeMillis() - startTime)
                    .build();
            
        } catch (Exception e) {
            log.error("完整问答处理异常", e);
            throw new RAGException(ErrorCode.LLM_UNAVAILABLE, "问答处理失败: " + e.getMessage());
        }
    }
    
    /**
     * 验证请求
     */
    private void validateRequest(ChatRequest request) {
        if (request == null) {
            throw new RAGException(ErrorCode.INVALID_REQUEST, "请求不能为空");
        }
        
        if (!StringUtils.hasText(request.getQuestion())) {
            throw new RAGException(ErrorCode.INVALID_REQUEST, "问题不能为空");
        }
        
        if (request.getQuestion().length() > 1000) {
            throw new RAGException(ErrorCode.INVALID_REQUEST, "问题长度不能超过1000个字符");
        }
        
        // 确保有会话ID
        if (!StringUtils.hasText(request.getSessionId())) {
            request.setSessionId(UUID.randomUUID().toString());
        }
    }
    
    /**
     * 获取或创建会话
     */
    private ChatSession getOrCreateSession(ChatRequest request) {
        String sessionId = request.getSessionId();
        
        ChatSession session = activeSessions.get(sessionId);
        if (session == null) {
            session = ChatSession.builder()
                    .sessionId(sessionId)
                    .userId(request.getUserId())
                    .createdAt(LocalDateTime.now())
                    .lastActiveAt(LocalDateTime.now())
                    .messageCount(0)
                    .status("active")
                    .build();
            
            activeSessions.put(sessionId, session);
            log.info("创建新会话: sessionId={}, userId={}", sessionId, request.getUserId());
        } else {
            session.setLastActiveAt(LocalDateTime.now());
        }
        
        return session;
    }
    
    /**
     * 创建状态响应
     */
    private ChatResponse createStatusResponse(ChatRequest request, String status) {
        return ChatResponse.builder()
                .sessionId(request.getSessionId())
                .answer(status)
                .type(ResponseType.STATUS)
                .timestamp(LocalDateTime.now())
                .build();
    }
    
    /**
     * 创建错误响应
     */
    private ChatResponse createErrorResponse(ChatRequest request, Throwable error) {
        String errorMessage;
        String errorCode;
        
        if (error instanceof RAGException) {
            RAGException ragException = (RAGException) error;
            errorMessage = ragException.getUserMessage();
            errorCode = ragException.getErrorCode().getCode();
        } else {
            errorMessage = "系统内部错误，请稍后重试";
            errorCode = ErrorCode.UNKNOWN_ERROR.getCode();
        }
        
        return ChatResponse.builder()
                .sessionId(request != null ? request.getSessionId() : null)
                .type(ResponseType.ERROR)
                .errorMessage(errorMessage)
                .errorCode(errorCode)
                .timestamp(LocalDateTime.now())
                .build();
    }
    
    /**
     * 会话信息类
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class ChatSession {
        private String sessionId;
        private String userId;
        private LocalDateTime createdAt;
        private LocalDateTime lastActiveAt;
        private int messageCount;
        private String status;
        
        public void incrementMessageCount() {
            this.messageCount++;
            this.lastActiveAt = LocalDateTime.now();
        }
    }
}