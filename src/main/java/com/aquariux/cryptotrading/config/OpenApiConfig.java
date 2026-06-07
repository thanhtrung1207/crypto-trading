package com.aquariux.cryptotrading.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cryptoTradingOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Crypto Trading API")
                        .version("1.0"));
    }
}
