package com.rag.knowledgebase.config;

import com.rag.knowledgebase.service.ai.OpenAIConfiguration;
import com.rag.knowledgebase.service.ai.QianwenConfiguration;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.util.concurrent.TimeUnit;

/**
 * WebClient配置类
 * 
 * 配置用于与各种AI API服务通信的WebClient实例。
 * 包括连接超时、读写超时等网络参数配置。
 * 支持Ollama、OpenAI等多种服务提供商。
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class WebClientConfiguration {
    
    private final OllamaConfiguration ollamaConfig;
    private final OpenAIConfiguration openaiConfig;
    private final QianwenConfiguration qianwenConfig;
    
    /**
     * Ollama服务的WebClient配置
     */
    @Bean("ollamaWebClient")
    public WebClient ollamaWebClient() {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 
                        (int) ollamaConfig.getConnectTimeout().toMillis())
                .doOnConnected(conn -> 
                        conn.addHandlerLast(new ReadTimeoutHandler(
                                ollamaConfig.getReadTimeout().toSeconds(), TimeUnit.SECONDS))
                            .addHandlerLast(new WriteTimeoutHandler(
                                ollamaConfig.getTimeout().toSeconds(), TimeUnit.SECONDS)));
        
        WebClient webClient = WebClient.builder()
                .baseUrl(ollamaConfig.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
        
        log.info("配置Ollama WebClient: baseUrl={}, timeout={}", 
                ollamaConfig.getBaseUrl(), ollamaConfig.getTimeout());
        
        return webClient;
    }
    
    /**
     * 保持向后兼容的默认WebClient（指向Ollama）
     */
    @Bean
    public WebClient webClient() {
        return ollamaWebClient();
    }
    
    /**
     * OpenAI服务的WebClient配置
     */
    @Bean("openaiWebClient")
    public WebClient openaiWebClient() {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 
                        (int) openaiConfig.getConnectTimeout().toMillis())
                .doOnConnected(conn -> 
                        conn.addHandlerLast(new ReadTimeoutHandler(
                                openaiConfig.getReadTimeout().toSeconds(), TimeUnit.SECONDS))
                            .addHandlerLast(new WriteTimeoutHandler(
                                openaiConfig.getTimeout().toSeconds(), TimeUnit.SECONDS)));
        
        WebClient webClient = WebClient.builder()
                .baseUrl(openaiConfig.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
        
        log.info("配置OpenAI WebClient: baseUrl={}, timeout={}", 
                openaiConfig.getBaseUrl(), openaiConfig.getTimeout());
        
        return webClient;
    }
    
    /**
     * 通义千问服务的WebClient配置
     */
    @Bean("qianwenWebClient")
    public WebClient qianwenWebClient() {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 
                        (int) qianwenConfig.getConnectTimeout().toMillis())
                .doOnConnected(conn -> 
                        conn.addHandlerLast(new ReadTimeoutHandler(
                                qianwenConfig.getReadTimeout().toSeconds(), TimeUnit.SECONDS))
                            .addHandlerLast(new WriteTimeoutHandler(
                                qianwenConfig.getTimeout().toSeconds(), TimeUnit.SECONDS)));
        
        WebClient webClient = WebClient.builder()
                .baseUrl(qianwenConfig.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
        
        log.info("配置通义千问 WebClient: baseUrl={}, timeout={}", 
                qianwenConfig.getBaseUrl(), qianwenConfig.getTimeout());
        
        return webClient;
    }
}