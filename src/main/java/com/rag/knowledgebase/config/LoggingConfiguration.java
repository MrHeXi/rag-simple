package com.rag.knowledgebase.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.TimeBasedRollingPolicy;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.CommonsRequestLoggingFilter;

import jakarta.annotation.PostConstruct;

/**
 * 日志配置类
 * 
 * 配置系统日志记录，包括文件日志、请求日志等
 */
@Slf4j
@Configuration
public class LoggingConfiguration {

    @Value("${logging.file.path:logs}")
    private String logPath;

    @Value("${logging.level.com.rag.knowledgebase:INFO}")
    private String applicationLogLevel;

    @Value("${logging.pattern.file:%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n}")
    private String fileLogPattern;

    /**
     * 初始化日志配置
     */
    @PostConstruct
    public void initializeLogging() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        
        // 配置应用程序日志级别
        Logger rootLogger = context.getLogger(Logger.ROOT_LOGGER_NAME);
        Logger appLogger = context.getLogger("com.rag.knowledgebase");
        appLogger.setLevel(Level.valueOf(applicationLogLevel));
        
        // 创建RAG系统专用的文件日志记录器
        createRAGFileAppender(context);
        
        // 创建错误日志记录器
        createErrorFileAppender(context);
        
        // 创建性能日志记录器
        createPerformanceFileAppender(context);
        
        log.info("日志配置初始化完成，日志路径: {}, 应用日志级别: {}", logPath, applicationLogLevel);
    }

    /**
     * 创建RAG系统文件日志记录器
     */
    private void createRAGFileAppender(LoggerContext context) {
        RollingFileAppender<ILoggingEvent> appender = new RollingFileAppender<>();
        appender.setContext(context);
        appender.setName("RAG_FILE");
        appender.setFile(logPath + "/rag-knowledge-base.log");

        // 配置滚动策略
        TimeBasedRollingPolicy<ILoggingEvent> rollingPolicy = new TimeBasedRollingPolicy<>();
        rollingPolicy.setContext(context);
        rollingPolicy.setParent(appender);
        rollingPolicy.setFileNamePattern(logPath + "/rag-knowledge-base.%d{yyyy-MM-dd}.%i.gz");
        rollingPolicy.setMaxHistory(30); // 保留30天
        rollingPolicy.start();

        // 配置编码器
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(context);
        encoder.setPattern(fileLogPattern);
        encoder.start();

        appender.setRollingPolicy(rollingPolicy);
        appender.setEncoder(encoder);
        appender.start();

        // 添加到RAG包的logger
        Logger ragLogger = context.getLogger("com.rag.knowledgebase");
        ragLogger.addAppender(appender);
        ragLogger.setAdditive(false); // 不继承root logger的appender
    }

    /**
     * 创建错误日志记录器
     */
    private void createErrorFileAppender(LoggerContext context) {
        RollingFileAppender<ILoggingEvent> appender = new RollingFileAppender<>();
        appender.setContext(context);
        appender.setName("ERROR_FILE");
        appender.setFile(logPath + "/error.log");

        // 配置滚动策略
        TimeBasedRollingPolicy<ILoggingEvent> rollingPolicy = new TimeBasedRollingPolicy<>();
        rollingPolicy.setContext(context);
        rollingPolicy.setParent(appender);
        rollingPolicy.setFileNamePattern(logPath + "/error.%d{yyyy-MM-dd}.%i.gz");
        rollingPolicy.setMaxHistory(90); // 错误日志保留90天
        rollingPolicy.start();

        // 配置编码器
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(context);
        encoder.setPattern("%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n%ex");
        encoder.start();

        // 配置过滤器，只记录ERROR级别
        ch.qos.logback.classic.filter.LevelFilter levelFilter = new ch.qos.logback.classic.filter.LevelFilter();
        levelFilter.setLevel(Level.ERROR);
        levelFilter.setOnMatch(ch.qos.logback.core.spi.FilterReply.ACCEPT);
        levelFilter.setOnMismatch(ch.qos.logback.core.spi.FilterReply.DENY);
        levelFilter.start();

        appender.setRollingPolicy(rollingPolicy);
        appender.setEncoder(encoder);
        appender.addFilter(levelFilter);
        appender.start();

        // 添加到root logger
        Logger rootLogger = context.getLogger(Logger.ROOT_LOGGER_NAME);
        rootLogger.addAppender(appender);
    }

    /**
     * 创建性能日志记录器
     */
    private void createPerformanceFileAppender(LoggerContext context) {
        RollingFileAppender<ILoggingEvent> appender = new RollingFileAppender<>();
        appender.setContext(context);
        appender.setName("PERFORMANCE_FILE");
        appender.setFile(logPath + "/performance.log");

        // 配置滚动策略
        TimeBasedRollingPolicy<ILoggingEvent> rollingPolicy = new TimeBasedRollingPolicy<>();
        rollingPolicy.setContext(context);
        rollingPolicy.setParent(appender);
        rollingPolicy.setFileNamePattern(logPath + "/performance.%d{yyyy-MM-dd}.%i.gz");
        rollingPolicy.setMaxHistory(7); // 性能日志保留7天
        rollingPolicy.start();

        // 配置编码器
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(context);
        encoder.setPattern("%d{yyyy-MM-dd HH:mm:ss.SSS} - %msg%n");
        encoder.start();

        appender.setRollingPolicy(rollingPolicy);
        appender.setEncoder(encoder);
        appender.start();

        // 创建性能专用logger
        Logger performanceLogger = context.getLogger("PERFORMANCE");
        performanceLogger.addAppender(appender);
        performanceLogger.setAdditive(false);
        performanceLogger.setLevel(Level.INFO);
    }

    /**
     * 配置HTTP请求日志
     */
    @Bean
    public CommonsRequestLoggingFilter requestLoggingFilter() {
        CommonsRequestLoggingFilter filter = new CommonsRequestLoggingFilter();
        filter.setIncludeClientInfo(true);
        filter.setIncludeQueryString(true);
        filter.setIncludePayload(true);
        filter.setMaxPayloadLength(1000);
        filter.setIncludeHeaders(false);
        filter.setBeforeMessagePrefix("REQUEST: ");
        filter.setAfterMessagePrefix("RESPONSE: ");
        return filter;
    }

    /**
     * 获取性能日志记录器
     */
    public static Logger getPerformanceLogger() {
        return (Logger) LoggerFactory.getLogger("PERFORMANCE");
    }

    /**
     * 记录性能指标
     */
    public static void logPerformance(String operation, long duration, Object... params) {
        Logger performanceLogger = getPerformanceLogger();
        StringBuilder sb = new StringBuilder();
        sb.append("OPERATION=").append(operation);
        sb.append(", DURATION=").append(duration).append("ms");
        
        if (params != null && params.length > 0) {
            for (int i = 0; i < params.length; i += 2) {
                if (i + 1 < params.length) {
                    sb.append(", ").append(params[i]).append("=").append(params[i + 1]);
                }
            }
        }
        
        performanceLogger.info(sb.toString());
    }

    /**
     * 记录业务操作日志
     */
    public static void logBusinessOperation(String operation, String result, Object... params) {
        Logger logger = (Logger) LoggerFactory.getLogger("com.rag.knowledgebase.business");
        StringBuilder sb = new StringBuilder();
        sb.append("BUSINESS_OPERATION=").append(operation);
        sb.append(", RESULT=").append(result);
        
        if (params != null && params.length > 0) {
            for (int i = 0; i < params.length; i += 2) {
                if (i + 1 < params.length) {
                    sb.append(", ").append(params[i]).append("=").append(params[i + 1]);
                }
            }
        }
        
        logger.info(sb.toString());
    }
}