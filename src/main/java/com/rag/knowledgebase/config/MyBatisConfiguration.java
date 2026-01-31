package com.rag.knowledgebase.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.knowledgebase.config.typehandler.JsonTypeHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;

/**
 * MyBatis配置类
 * 
 * 配置MyBatis的SqlSessionFactory、类型处理器和映射器扫描。
 * 支持JSON类型的自动序列化和反序列化。
 */
@Slf4j
@Configuration
@MapperScan("com.rag.knowledgebase.mapper")
public class MyBatisConfiguration {

    /**
     * 配置SqlSessionFactory
     * 
     * @param dataSource 数据源
     * @param objectMapper JSON序列化器
     * @return SqlSessionFactory实例
     */
    @Bean
    public SqlSessionFactory sqlSessionFactory(DataSource dataSource, ObjectMapper objectMapper) throws Exception {
        SqlSessionFactoryBean sessionFactory = new SqlSessionFactoryBean();
        sessionFactory.setDataSource(dataSource);
        
        // 设置MyBatis配置
        org.apache.ibatis.session.Configuration configuration = new org.apache.ibatis.session.Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setUseGeneratedKeys(true);
        configuration.setDefaultExecutorType(org.apache.ibatis.session.ExecutorType.REUSE);
        
        // 注册JSON类型处理器
        configuration.getTypeHandlerRegistry().register(JsonTypeHandler.class);
        
        sessionFactory.setConfiguration(configuration);
        
        // 设置映射文件位置（如果存在）
        try {
            sessionFactory.setMapperLocations(
                new PathMatchingResourcePatternResolver().getResources("classpath:mapper/*.xml")
            );
        } catch (Exception e) {
            // 映射文件不存在时忽略，使用注解方式
            log.debug("No mapper XML files found, using annotation-based mapping");
        }
        
        return sessionFactory.getObject();
    }
}