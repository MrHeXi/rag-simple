package com.rag.knowledgebase;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * RAG知识库系统主应用程序类
 * 
 * 这是Spring Boot应用程序的入口点，负责启动整个RAG知识库系统。
 * 系统支持PDF、WORD文档的摄取、向量化存储和基于检索增强生成的智能问答功能。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class RagKnowledgeBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagKnowledgeBaseApplication.class, args);
    }
}