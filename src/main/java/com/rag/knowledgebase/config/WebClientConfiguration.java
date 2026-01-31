package com.rag.knowledgebase.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.util.concurrent.TimeUnit;

/**
 * WebClient配置类
 * 
 * 配置用于与Ollama API通信的WebClient实例。
 * 包括连接超时、读写超时等网络参数配置。
 */
@Configuration
@RequiredArgsConstructor
public class WebClientConfiguration {
    
    private final OllamaConfiguration ollamaConfig;
    
    /**
     * 创建配置好的WebClient Bean
     * 
     * @return 配置好的WebClient实例
     */
    @Bean
    public WebClient webClient() {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 
                        (int) ollamaConfig.getConnectTimeout().toMillis())
                .doOnConnected(conn -> 
                        conn.addHandlerLast(new ReadTimeoutHandler(
                                ollamaConfig.getReadTimeout().toSeconds(), TimeUnit.SECONDS))
                            .addHandlerLast(new WriteTimeoutHandler(
                                ollamaConfig.getTimeout().toSeconds(), TimeUnit.SECONDS)));
        
        return WebClient.builder()
                .baseUrl(ollamaConfig.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}