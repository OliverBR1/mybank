package com.techoliver.gateway;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.session.MapSession;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.data.redis.RedisSessionMapper;
import org.springframework.session.data.redis.RedisSessionRepository;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.FlashMapManager;

import java.util.Map;

/**
 * The sessions live in Redis, so they outlive the gateway and work in any instance of it. A session that cannot be
 * read, such as one saved by another version of Spring, counts as expired: the user logs in again.
 */
@Configuration
class SessionConfig {

    private static final Object UNREADABLE = new Object();

    /** Spring Session looks for this bean by name. */
    @Bean
    RedisSerializer<Object> springSessionDefaultRedisSerializer() {
        return new JdkSerializationRedisSerializer(SessionConfig.class.getClassLoader()) {
            @Override
            public Object deserialize(byte[] bytes) {
                try {
                    return super.deserialize(bytes);
                } catch (SerializationException e) {
                    return UNREADABLE;
                }
            }
        };
    }

    @Bean
    SessionRepositoryCustomizer<RedisSessionRepository> unreadableSessionsAreExpired() {
        var mapper = new RedisSessionMapper();
        return repository -> repository.setRedisSessionMapper((id, entries) -> read(mapper, id, entries));
    }

    /** The gateway has no flash attributes, and the default reads the session even for the public files of the site. */
    @Bean
    FlashMapManager flashMapManager() {
        return new FlashMapManager() {
            @Override
            public FlashMap retrieveAndUpdate(HttpServletRequest request, HttpServletResponse response) {
                return null;
            }

            @Override
            public void saveOutputFlashMap(FlashMap flashMap, HttpServletRequest request,
                                           HttpServletResponse response) {
                // Nothing to save.
            }
        };
    }

    /** The repository deletes the session when this returns null. */
    private static MapSession read(RedisSessionMapper mapper, String id, Map<String, Object> entries) {
        if (entries.containsValue(UNREADABLE)) {
            return null;
        }
        try {
            return mapper.apply(id, entries);
        } catch (IllegalStateException e) {
            // Incomplete: a request was saving the session while a logout deleted it.
            return null;
        }
    }
}
