package org.example.collaborativefileeditor.documentservice.config;

import org.example.collaborativefileeditor.documentservice.model.Document;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.r2dbc.mapping.event.AfterConvertCallback;
import reactor.core.publisher.Mono;

@Configuration
public class DataCallbackConfig {

    @Bean
    public AfterConvertCallback<Document> documentAfterConvertCallback() {
        return (document, sqlIdentifier) -> {
            document.setNew(false);
            return Mono.just(document);
        };
    }
}
