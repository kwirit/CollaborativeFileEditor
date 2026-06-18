package org.example.collaborativefileeditor.collaborationservice.redis;

import jakarta.annotation.PostConstruct;
import org.example.collaborativefileeditor.collaborationservice.session.SessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.ReactiveRedisMessageListenerContainer;
import reactor.core.publisher.Mono;

@Configuration
public class RedisConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisConfig.class);

    @Bean
    public ReactiveStringRedisTemplate redisTemplate(ReactiveRedisConnectionFactory factory) {
        return new ReactiveStringRedisTemplate(factory);
    }

    @Bean
    public ReactiveRedisMessageListenerContainer redisContainer(ReactiveRedisConnectionFactory factory) {
        return new ReactiveRedisMessageListenerContainer(factory);
    }

    @Bean
    public RedisSubscriber redisSubscriber(SessionManager sessionManager,
                                            ReactiveRedisMessageListenerContainer container) {
        return new RedisSubscriber(sessionManager, container);
    }

    public static class RedisSubscriber {

        private final SessionManager sessionManager;
        private final ReactiveRedisMessageListenerContainer container;

        RedisSubscriber(SessionManager sessionManager,
                         ReactiveRedisMessageListenerContainer container) {
            this.sessionManager = sessionManager;
            this.container = container;
        }

        @PostConstruct
        public void subscribe() {
            container.receive(PatternTopic.of("doc:*:events"))
                    .flatMap(message -> {
                        String channel = message.getChannel();
                        String body = message.getMessage();
                        String docId = channel.split(":")[1];
                        if (sessionManager.hasSessions(docId)) {
                            sessionManager.broadcastAll(docId, body);
                        }
                        return Mono.empty();
                    })
                    .doOnError(e -> log.error("Redis subscription error", e))
                    .subscribe();
        }
    }
}
