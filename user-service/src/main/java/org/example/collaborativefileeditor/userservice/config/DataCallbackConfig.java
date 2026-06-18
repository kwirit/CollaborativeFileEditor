package org.example.collaborativefileeditor.userservice.config;

import org.example.collaborativefileeditor.userservice.model.User;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.r2dbc.mapping.event.AfterConvertCallback;
import reactor.core.publisher.Mono;

@Configuration
public class DataCallbackConfig {

    @Bean
    public AfterConvertCallback<User> userAfterConvertCallback() {
        return (user, sqlIdentifier) -> {
            user.setNew(false);
            return Mono.just(user);
        };
    }
}
