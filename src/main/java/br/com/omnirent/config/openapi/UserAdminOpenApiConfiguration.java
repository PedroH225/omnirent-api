package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.Arrays;
import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.common.enums.UserStatus;
import br.com.omnirent.user.UserAdminController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.tags.Tag;

@Configuration(proxyBeanMethods = false)
public class UserAdminOpenApiConfiguration {

    static final String ADMINISTRATION = "Administration";

    @Bean
    OpenApiCustomizer administrationSection() {
        return openApi -> {
            if (openApi.getPaths() != null
                    && (openApi.getPaths().containsKey("/admin/users") || openApi.getPaths().containsKey("/admin/items"))) {
                openApi.addTagsItem(new Tag().name(ADMINISTRATION)
                        .description("At startup outside the test profile, AdminInitializer creates the admin account "
                                + "from `ADMIN_EMAIL`, `ADMIN_NAME`, `ADMIN_PASSWORD`, and `ADMIN_USERNAME` "
                                + "if the configured email is unused. Sign in with the provisioned account to use these endpoints."));
            }
        };
    }

    @Bean
    OperationCustomizer userAdminOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != UserAdminController.class) {
                return operation;
            }

            SecurityRequirement security = new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN);
            switch (handler.getMethod().getName()) {
                case "findUsers" -> documentSearch(operation);
                case "toggleUserBanStatus" -> {
                    documentBanToggle(operation);
                    security.addList(OpenApiConfiguration.CSRF_TOKEN);
                }
                default -> { return operation; }
            }

            operation.setTags(List.of(ADMINISTRATION));
            operation.setSecurity(List.of(security));
            addError(operation, "401", "AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required.");
            addError(operation, "429", "RATE_LIMIT_EXCEEDED. The request limit was exceeded.");
            addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be completed.");
            return operation;
        };
    }

    private void documentSearch(Operation operation) {
        operation.setSummary("Search users");
        operation.setDescription("Requires ROLE_ADMIN. If status is omitted, returns only active and inactive users.");
        StringSchema status = new StringSchema();
        status.setEnum(Arrays.stream(UserStatus.values()).map(UserStatus::name).toList());
        operation.setParameters(List.of(
                query("username", "Case-insensitive partial username match.", new StringSchema()),
                query("status", "Filter by a single account status.", status),
                query("page", "Zero-based page index.", new IntegerSchema()).example(0),
                query("size", "Number of results per page.", new IntegerSchema()).example(20),
                query("sort", "Sort by property and direction. Repeat the parameter to add sort criteria.",
                        new ArraySchema().items(new StringSchema())).example(List.of("username,asc"))));
        operation.getResponses().get("200").setDescription("A page of matching user summaries.");
        addError(operation, "400", "ILLEGAL_ENUMERATION. The supplied status is invalid.");
        addError(operation, "403", "FORBIDDEN. The authenticated user lacks ROLE_ADMIN.");
    }

    private void documentBanToggle(Operation operation) {
        operation.setSummary("Toggle a user's ban");
        operation.setDescription("Requires ROLE_ADMIN and CSRF. A banned account becomes active. "
                + "An active or inactive account becomes banned. The target user's access tokens are invalidated.");
        operation.getParameters().stream()
                .filter(parameter -> "path".equals(parameter.getIn()) && "id".equals(parameter.getName()))
                .findFirst().orElseThrow().setDescription("Identifier of the account whose ban status changes.");
        operation.getResponses().addApiResponse("200", new ApiResponse()
                .description("Ban status changed. The response body is empty."));
        addError(operation, "403", "FORBIDDEN. The authenticated user lacks ROLE_ADMIN or the CSRF token is missing or invalid.");
        addError(operation, "404", "USER_NOT_FOUND. The target account does not exist.");
        addError(operation, "409", "OPTIMISTIC_LOCK. The status or token version update could not be applied.");
    }

    private Parameter query(String name, String description, Schema<?> schema) {
        return new Parameter().name(name).in("query").required(false).description(description).schema(schema);
    }

    private void addError(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(OpenApiConfiguration.apiErrorSchema()))));
    }
}
