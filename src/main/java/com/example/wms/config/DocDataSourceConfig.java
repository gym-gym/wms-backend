package com.example.wms.config;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.seata.rm.datasource.DataSourceProxy;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

@Configuration
@MapperScan(basePackages = "com.example.wms.mapper.doc", sqlSessionFactoryRef = "docSqlSessionFactory")
public class DocDataSourceConfig {

    @Bean(name = "docRawDataSource")
    @ConfigurationProperties(prefix = "spring.datasource.doc")
    public DataSource docRawDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean(name = "docDataSource")
    public DataSourceProxy docDataSource(@Qualifier("docRawDataSource") DataSource raw) {
        return new DataSourceProxy(raw);
    }

    @Bean(name = "docSqlSessionFactory")
    public SqlSessionFactory docSqlSessionFactory(@Qualifier("docDataSource") DataSource dataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        factory.setConfiguration(configuration);

        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(com.baomidou.mybatisplus.annotation.DbType.MYSQL));
        factory.setPlugins(interceptor);

        return factory.getObject();
    }

    @Bean(name = "docSqlSessionTemplate")
    public SqlSessionTemplate docSqlSessionTemplate(@Qualifier("docSqlSessionFactory") SqlSessionFactory factory) {
        return new SqlSessionTemplate(factory);
    }

    @Bean(name = "docTransactionManager")
    public PlatformTransactionManager docTransactionManager(@Qualifier("docDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean(name = "docTransactionTemplate")
    public TransactionTemplate docTransactionTemplate(
            @Qualifier("docTransactionManager") PlatformTransactionManager transactionManager) {
        return new TransactionTemplate(transactionManager);
    }
}
