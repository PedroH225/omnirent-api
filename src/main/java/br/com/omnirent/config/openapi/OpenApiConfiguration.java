package br.com.omnirent.config.openapi;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

import br.com.omnirent.config.properties.AppLocale;
import br.com.omnirent.exception.common.ApiErrorResponse;
import br.com.omnirent.exception.common.ValidationErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration(proxyBeanMethods = false)
@PropertySource("classpath:openapi.properties")
public class OpenApiConfiguration {

    static final String ACCESS_TOKEN = "accessToken";
    static final String CSRF_TOKEN = "csrfToken";
    static final String JSON = "application/json";

    @Bean
    OpenAPI omnirentOpenApi() {
        Components components = new Components()
                .addSecuritySchemes(ACCESS_TOKEN, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.COOKIE)
                        .name("access_token")
                        .description("JWT cookie set by the application after sign-in."))
                .addSecuritySchemes(CSRF_TOKEN, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .name("X-XSRF-TOKEN")
                        .description("Send the value of the XSRF-TOKEN cookie issued by GET /auth/csrf. "
                                + "Swagger UI sends this header automatically from the browser cookie."));
        ModelConverters.getInstance().read(ApiErrorResponse.class).forEach(components::addSchemas);
        ModelConverters.getInstance().readAll(ValidationErrorResponse.class).forEach(components::addSchemas);

        return new OpenAPI()
                .info(new Info().title("OmniRent API").version("v1"))
                .components(components);
    }

    static Schema<?> apiErrorSchema() {
        return new Schema<>().$ref("#/components/schemas/ApiErrorResponse");
    }

    static Parameter acceptLanguageHeader(String description) {
        StringSchema language = new StringSchema();
        language.setEnum(AppLocale.SUPPORTED_LOCALES.stream().sorted().toList());
        return new Parameter().in("header").name("Accept-Language").required(false)
                .schema(language).example("en-US").description(description);
    }
}
