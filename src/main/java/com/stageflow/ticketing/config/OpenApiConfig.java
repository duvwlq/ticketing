package com.stageflow.ticketing.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI stageFlowOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("StageFlow API")
                        .description("Simple ticket reservation API for learning and portfolio use.")
                        .version("v1")
                        .contact(new Contact()
                                .name("StageFlow")
                                .email("stageflow@example.com")));
    }
}