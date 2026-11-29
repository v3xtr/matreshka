package com.matreshka.profile_service.internal.configs;

import com.fasterxml.jackson.databind.JavaType;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Iterator;

@Configuration
public class CustomOpenApi {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Profile Service API")
                        .version("1.0")
                        .description("""
                                    Сервис для работы с объявлениями (Profile).
                                
                                    ⚠️ Важно:
                                    Все запросы должны выполняться с `withCredentials: true`,
                                    чтобы передавались cookies.
                                """))
                .addServersItem(new Server().url("/"));
    }

    @Bean
    public GroupedOpenApi publicApi() {
        return GroupedOpenApi.builder()
                .group("profile-service")
                .pathsToMatch("/api/profile/**")
                .build();
    }

    @Bean
    public ModelConverter jsonNullableConverter() {
        return (type, context, chain) -> {
            JavaType javaType = Json.mapper().constructType(type.getType());
            if (javaType.getRawClass() == JsonNullable.class) {
                AnnotatedType innerType = new AnnotatedType(javaType.containedTypeOrUnknown(0))
                        .ctxAnnotations(type.getCtxAnnotations())
                        .resolveAsRef(type.isResolveAsRef());
                return context.resolve(innerType);
            }
            return chain.hasNext() ? chain.next().resolve(type, context, chain) : null;
        };
    }
}