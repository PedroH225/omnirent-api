package br.com.omnirent.config.openapi;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

import br.com.omnirent.config.properties.AppLocale;
import br.com.omnirent.exception.common.ApiErrorResponse;
import br.com.omnirent.exception.common.ValidationErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;

@Configuration(proxyBeanMethods = false)
@PropertySource("classpath:openapi.properties")
public class OpenApiConfiguration {

    static final String ACCESS_TOKEN = "accessToken";
    static final String CSRF_TOKEN = "csrfToken";
    static final String JSON = "application/json";

    @Bean
    OpenApiCustomizer swaggerTagOrder() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            Set<String> usedTags = openApi.getPaths().values().stream()
                    .flatMap(path -> path.readOperations().stream())
                    .map(Operation::getTags)
                    .filter(Objects::nonNull)
                    .flatMap(List::stream)
                    .collect(Collectors.toSet());
            List<Tag> orderedTags = List.of(
                    new Tag().name(AuthenticationOpenApiConfiguration.AUTHENTICATION)
                            .description("Register, sign in, and sign out. "
                                    + "Run **GET /auth/csrf** first, before registration, sign-in, or sign-out. "
                                    + "Swagger UI sends the token automatically. After signing in or out, "
                                    + "run this request again before your next write."),
                    new Tag().name("Categories")
                            .description("Browse the categories and subcategories used to organize item listings."),
                    new Tag().name("Addresses")
                            .description("View and manage saved addresses, including pickup locations for your items."),
                    new Tag().name("Items")
                            .description("Browse available equipment and manage your rental listings, "
                                    + "including availability, pickup address, and subcategory."),
                    new Tag().name("Rentals")
                            .description("Request a rental, view rentals as an owner or renter, "
                                    + "and manage preparation, shipping, use, returns, and cancellation."),
                    new Tag().name("Payments")
                            .description("Retrieve a rental's Stripe checkout URL and review its payment history."),
                    new Tag().name("Users")
                            .description("Look up users and manage your own profile, account status, and preferences."),
                    new Tag().name(UserAdminOpenApiConfiguration.ADMINISTRATION)
                            .description("Search user accounts and items, manage bans, and moderate listings. "
                                    + "At startup outside the test profile, AdminInitializer creates the admin account "
                                    + "from `ADMIN_EMAIL`, `ADMIN_NAME`, `ADMIN_PASSWORD`, and `ADMIN_USERNAME` "
                                    + "if the configured email is unused. Sign in with the provisioned account to use these endpoints."));
            openApi.setTags(orderedTags.stream().filter(tag -> usedTags.contains(tag.getName())).toList());
        };
    }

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
