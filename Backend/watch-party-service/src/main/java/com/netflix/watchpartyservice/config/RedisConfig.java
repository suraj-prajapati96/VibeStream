package com.netflix.watchpartyservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfig {

    /**
     * Readable string keys; values use Java serialization (the model records are Serializable).
     * Named "redisTemplate" so Spring Boot's default template backs off.
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        StringRedisSerializer keys = new StringRedisSerializer();
        template.setKeySerializer(keys);
        template.setHashKeySerializer(keys);
        template.afterPropertiesSet();
        return template;
    }
}
