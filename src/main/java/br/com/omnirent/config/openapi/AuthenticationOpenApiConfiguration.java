package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.security.auth.AuthenticationController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.tags.Tag;

@Configuration(proxyBeanMethods = false)
public class AuthenticationOpenApiConfiguration {

    private static final String AUTHENTICATION = "Authentication";
    private static final String CSRF_PATH = "/auth/csrf";

    @Bean
    OpenApiCustomizer authenticationSection() {
        return openApi -> {
            Paths paths = openApi.getPaths();
            if (paths == null || !paths.containsKey(CSRF_PATH)) {
                return;
            }

            Paths orderedPaths = new Paths().addPathItem(CSRF_PATH, paths.get(CSRF_PATH));
            orderedPaths.putAll(paths);
            orderedPaths.setExtensions(paths.getExtensions());
            openApi.setPaths(orderedPaths);
            openApi.addTagsItem(new Tag().name(AUTHENTICATION)
                    .description("Run **GET /auth/csrf** first, before registration, sign-in, or sign-out. "
                            + "Swagger UI sends the token automatically. After signing in or out, "
                            + "run this request again before your next write."));
        };
    }

    @Bean
    OperationCustomizer authenticationOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != AuthenticationController.class) {
                return operation;
            }

            operation.setTags(List.of(AUTHENTICATION));
            operation.setSecurity(List.of());
            switch (handler.getMethod().getName()) {
                case "csrf" -> documentCsrf(operation);
                case "register" -> documentRegistration(operation);
                case "login" -> documentLogin(operation);
                case "logout" -> documentLogout(operation);
                default -> { return operation; }
            }

            addError(operation, "429", "RATE_LIMIT_EXCEEDED. The request limit was exceeded.");
            return operation;
        };
    }

    private void documentCsrf(Operation operation) {
        operation.setSummary("Get a CSRF token");
        // Spring Security supplies the controller argument from the request context.
        operation.setParameters(null);
        operation.setDescription("Call this endpoint before registration, sign-in, or sign-out. "
                + "Swagger UI reads the XSRF-TOKEN cookie and sends its value in the X-XSRF-TOKEN request header. "
                + "Anonymous access is allowed.");
        operation.getResponses().get("200").description("The CSRF token metadata and value.")
                .addHeaderObject("Set-Cookie", cookieHeader("Sets the XSRF-TOKEN cookie when a token is issued."));
        addError(operation, "401", "INVALID_TOKEN. The supplied login cookie is invalid or expired.");
        addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be completed.");
    }

    private void documentRegistration(Operation operation) {
        operation.setSummary("Register a user");
        operation.setDescription("Create a local account. Sign in separately to obtain an access token cookie. "
                + "The birth date must be in the past. Password confirmation must match the password.");
        operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                "Preferred account language. Unsupported or omitted values use the application default."));
        operation.addParametersItem(requestHeader("Timezone", false,
                "Account time zone. Invalid or omitted values use the application default.").example("America/Sao_Paulo"));
        operation.getResponses().addApiResponse("200", new ApiResponse().description("Account created. The response body is empty."));
        requireCsrf(operation, new SecurityRequirement());
        addError(operation, "401", "INVALID_TOKEN. The supplied login cookie is invalid or expired.");
        operation.getResponses().addApiResponse("409", errorResponse(
                "VALIDATION_ERROR. One or more fields failed validation, the email or username is already in use, "
                        + "or the passwords do not match.",
                new Schema<>().$ref("#/components/schemas/ValidationErrorResponse")));
        addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be read or completed.");
    }

    private void documentLogin(Operation operation) {
        operation.setSummary("Sign in with email and password");
        operation.setDescription("Sign in as an active user. The browser stores the access_token cookie "
                + "and sends it with subsequent same-origin requests.");
        operation.getResponses().addApiResponse("200", new ApiResponse().description("Signed in. The response body is empty.")
                .addHeaderObject("Set-Cookie", cookieHeader("Sets the HttpOnly, Secure access_token cookie with SameSite=Lax.")));
        requireCsrf(operation, new SecurityRequirement());
        addError(operation, "401", "INVALID_CREDENTIALS. The credentials are invalid or the account is inactive or banned. "
                + "INVALID_TOKEN. The supplied login cookie is invalid or expired.");
        addError(operation, "500", "AUTHENTICATION_SERVICE_ERROR or INTERNAL_SERVER_ERROR. The sign-in request could not be completed.");
    }

    private void documentLogout(Operation operation) {
        operation.setSummary("Sign out");
        operation.setDescription("Invalidate the authenticated user's access tokens and expire the access_token cookie.");
        operation.getResponses().addApiResponse("200", new ApiResponse().description("Signed out. The response body is empty.")
                .addHeaderObject("Set-Cookie", cookieHeader("Expires the access_token cookie.")));
        requireCsrf(operation, new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN));
        addError(operation, "401", "AUTHENTICATION_REQUIRED. A login cookie is required. INVALID_TOKEN. The cookie is invalid or expired.");
        addError(operation, "409", "OPTIMISTIC_LOCK. The user token version could not be updated.");
        addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be completed.");
    }

    private void requireCsrf(Operation operation, SecurityRequirement requirement) {
        operation.setSecurity(List.of(requirement.addList(OpenApiConfiguration.CSRF_TOKEN)));
        addError(operation, "403", "FORBIDDEN. The CSRF token is missing or invalid.");
    }

    private Parameter requestHeader(String name, boolean required, String description) {
        return new Parameter().name(name).in("header").required(required).description(description).schema(new StringSchema());
    }

    private Header cookieHeader(String description) {
        return new Header().description(description).schema(new StringSchema());
    }

    private void addError(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, errorResponse(description, OpenApiConfiguration.apiErrorSchema()));
    }

    private ApiResponse errorResponse(String description, Schema<?> schema) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(schema)));
    }
}
