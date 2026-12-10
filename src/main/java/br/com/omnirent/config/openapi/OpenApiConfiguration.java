package br.com.omnirent.config.openapi;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

import br.com.omnirent.exception.common.ApiErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration(proxyBeanMethods = false)
@PropertySource("classpath:openapi.properties")
public class OpenApiConfiguration {

    static final String ACCESS_TOKEN = "accessToken";

    @Bean
    OpenAPI omnirentOpenApi() {
        Components components = new Components()
                .addSecuritySchemes(ACCESS_TOKEN, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.COOKIE)
                        .name("access_token")
                        .description("JWT cookie set by the application after sign-in."));
        ModelConverters.getInstance().read(ApiErrorResponse.class).forEach(components::addSchemas);

        return new OpenAPI()
                .info(new Info().title("OmniRent API").version("v1"))
                .components(components);
    }

    static Schema<?> apiErrorSchema() {
        return new Schema<>().$ref("#/components/schemas/ApiErrorResponse");
    }
}
