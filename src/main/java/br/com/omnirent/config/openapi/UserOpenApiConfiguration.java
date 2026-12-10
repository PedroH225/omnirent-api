package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.List;
import java.util.Map;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.user.UserController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class UserOpenApiConfiguration {

    @Bean
    OperationCustomizer userOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != UserController.class) {
                return operation;
            }

            String method = handler.getMethod().getName();
            switch (method) {
                case "findById" -> {
                    describe(operation, "Get my profile", "Profile details for the signed-in user.");
                    addUserNotFound(operation);
                }
                case "findLoggedUser" -> {
                    describe(operation, "Get my session profile", "Session profile and authorities for the signed-in user.");
                    addUserNotFound(operation);
                }
                case "getEnums" -> {
                    describe(operation, "List user status options", "User status values and localized labels.");
                    operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                            "Preferred language for user status labels. Defaults to English."));
                }
                case "updateUser" -> documentProfileUpdate(operation);
                case "changeUserStatus" -> documentStatusChange(operation);
                case "changeUserPreferences" -> documentPreferences(operation);
                default -> { return operation; }
            }

            operation.setTags(List.of("Users"));
            SecurityRequirement security = new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN);
            if (method.equals("updateUser") || method.equals("changeUserStatus") || method.equals("changeUserPreferences")) {
                security.addList(OpenApiConfiguration.CSRF_TOKEN);
            }
            operation.setSecurity(List.of(security));
            addError(operation, "401", "AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required.");
            addError(operation, "429", "RATE_LIMIT_EXCEEDED. The request limit was exceeded.");
            addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be completed.");
            return operation;
        };
    }

    private void documentProfileUpdate(Operation operation) {
        describe(operation, "Update my profile", "The updated profile details.");
        operation.getRequestBody().setDescription("Supply all profile fields. The birth date must be earlier than today.");
        operation.getRequestBody().getContent().get(JSON).setExample(Map.of(
                "name", "Example User", "username", "example-user",
                "email", "user@example.com", "birthDate", "1990-01-01"));
        addUserNotFound(operation);
        addError(operation, "403", "FORBIDDEN. The CSRF token is missing or invalid.");
        operation.getResponses().addApiResponse("409", error(
                "VALIDATION_ERROR for invalid fields or a duplicate username or email. "
                        + "OPTIMISTIC_LOCK if the profile update could not be applied.",
                new ComposedSchema()
                        .addAnyOfItem(new Schema<>().$ref("#/components/schemas/ValidationErrorResponse"))
                        .addAnyOfItem(OpenApiConfiguration.apiErrorSchema())));
    }

    private void documentStatusChange(Operation operation) {
        operation.setSummary("Toggle my account status");
        operation.setDescription("Toggle the signed-in account between active and inactive. "
                + "Deactivation invalidates access tokens and expires the login cookie.");
        operation.getResponses().addApiResponse("200", new ApiResponse()
                .description("Account status updated. The response body is empty.")
                .addHeaderObject("Set-Cookie", new Header().schema(new StringSchema())
                        .description("Expires the access_token cookie when the account becomes inactive.")));
        addUserNotFound(operation);
        addError(operation, "403", "FORBIDDEN if the CSRF token is missing or invalid. "
                + "USER_BANNED if a banned user attempts to change their status.");
        addError(operation, "409", "OPTIMISTIC_LOCK. The status or token version update could not be applied.");
    }

    private void documentPreferences(Operation operation) {
        describe(operation, "Update my preferences", "The resolved values for supplied preferences. Omitted values may be null.");
        operation.getRequestBody().setDescription("Supply locale (en-US or pt-BR), an IANA time zone, or both. "
                + "Omitted or null values retain the stored preference. Unsupported values use the application default.");
        operation.getRequestBody().getContent().get(JSON).setExample(Map.of("locale", "en-US", "timezone", "America/Sao_Paulo"));
        addError(operation, "403", "FORBIDDEN. The CSRF token is missing or invalid.");
        addError(operation, "409", "OPTIMISTIC_LOCK. The preference update could not be applied.");
    }

    private void describe(Operation operation, String summary, String response) {
        operation.setSummary(summary);
        operation.getResponses().get("200").setDescription(response);
    }

    private void addUserNotFound(Operation operation) {
        addError(operation, "404", "USER_NOT_FOUND. The signed-in user does not exist.");
    }

    private void addError(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, error(description, OpenApiConfiguration.apiErrorSchema()));
    }

    private ApiResponse error(String description, Schema<?> schema) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(schema)));
    }
}
