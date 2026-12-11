package com.bolsadeideas.springboot.app.config;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaEjecutor;

import java.util.concurrent.TimeUnit;

@TestConfiguration
@EnableCaching
@EnableAutoConfiguration(exclude = {
    RedisAutoConfiguration.class,
    RedisRepositoriesAutoConfiguration.class
})
public class TestConfig {

    @Bean
    @Primary
    public CacheManager testCacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setCaffeine(
            Caffeine.newBuilder()
                .maximumSize(100)
                .expireAfterWrite(1, TimeUnit.MINUTES)
        );
        return cacheManager;
    }

    /** P-120: la auditoría se guarda en el hilo de la prueba (sin esperas). */
    @Bean
    @Primary
    public AuditoriaEjecutor auditoriaEjecutorSincrono() {
        return AuditoriaEjecutor.sincrono();
    }

    @MockBean
    private StringRedisTemplate stringRedisTemplate;
}
