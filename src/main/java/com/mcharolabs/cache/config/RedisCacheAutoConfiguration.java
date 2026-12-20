package com.mcharolabs.cache.config;

import com.mcharolabs.cache.repository.support.CacheRepositoriesRegistrar;
import com.mcharolabs.cache.service.CacheService;
import com.mcharolabs.cache.service.RedisCacheService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Registers a {@link CacheService} and a proxy bean for every {@code CacheRepository} interface found
 * in the application's packages.
 *
 * <p>Define your own {@link CacheService} bean to replace the default one.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
@AutoConfiguration(after = DataRedisAutoConfiguration.class)
@EnableConfigurationProperties(RedisCacheProperties.class)
@Import(CacheRepositoriesRegistrar.class)
public class RedisCacheAutoConfiguration {

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(CacheService.class)
    public RedisCacheService cacheService(StringRedisTemplate redisTemplate, RedisCacheProperties properties) {
        return new RedisCacheService(redisTemplate, properties);
    }
}
