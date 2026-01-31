package com.rag.knowledgebase.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis配置类
 * 
 * 配置RedisTemplate，用于向量存储和缓存功能。
 */
@Slf4j
@Configuration
public class RedisConfiguration {
    
    /**
     * 配置RedisTemplate
     * 用于Redis操作
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        
        // 设置序列化器
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer jsonSerializer = new GenericJackson2JsonRedisSerializer();
        
        // Key和HashKey使用String序列化
        template.setKeySerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);
        
        // Value和HashValue使用JSON序列化
        template.setValueSerializer(stringSerializer); // 改为String序列化以支持简化的Redis存储
        template.setHashValueSerializer(stringSerializer);
        
        template.setDefaultSerializer(stringSerializer);
        template.afterPropertiesSet();
        
        log.info("Configured RedisTemplate with String serialization");
        return template;
    }
}