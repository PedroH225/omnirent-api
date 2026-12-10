package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;
import static br.com.omnirent.config.openapi.UserAdminOpenApiConfiguration.ADMINISTRATION;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.common.enums.ItemStatus;
import br.com.omnirent.item.ItemAdminController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class ItemAdminOpenApiConfiguration {

    @Bean
    OperationCustomizer itemAdminOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != ItemAdminController.class) {
                return operation;
            }

            String method = handler.getMethod().getName();
            switch (method) {
                case "searchItems" -> documentSearch(operation);
                case "findItemUnderAnalisys" -> {
                    operation.setSummary("List items awaiting review");
                    operation.setParameters(pageParameters());
                    operation.getResponses().get("200").setDescription(
                            "A page of items in ANALISYS status, including their images.");
                }
                case "getRejectedEnums" -> {
                    operation.setSummary("List item rejection reasons");
                    operation.getResponses().get("200").setDescription("Rejection reason codes with localized labels.");
                }
                case "approveItem" -> {
                    operation.setSummary("Approve an item");
                    documentModeration(operation, "The item moves from ANALISYS to AVAILABLE.",
                            "REQUIRE_ANALISYS_ERROR if the item is outside ANALISYS status. ");
                }
                case "rejectItem" -> {
                    operation.setSummary("Reject an item");
                    documentModeration(operation, "The item moves from ANALISYS to BLOCKED. "
                                    + "If requested, the owner is banned and their access tokens are invalidated "
                                    + "when the owner was previously unbanned.",
                            "REQUIRE_ANALISYS_ERROR if the item is outside ANALISYS status. ");
                    operation.getRequestBody().setDescription("Supply a reason code from GET /admin/items/enums. "
                            + "Set banOwner to true to also ban the owner. It defaults to false.");
                    operation.getRequestBody().getContent().get(JSON)
                            .setExample(Map.of("reason", "INVALID_IMAGES", "banOwner", false));
                    addError(operation, "400", "ILLEGAL_ENUMERATION. The rejection reason code is invalid.");
                    addError(operation, "404", "ITEM_NOT_FOUND if the item does not exist. "
                            + "USER_NOT_FOUND if the owner cannot be found when applying the ban.");
                }
                case "toggleItemBlockedStatus" -> {
                    operation.setSummary("Toggle an item's blocked status");
                    documentModeration(operation, "A BLOCKED item becomes UNAVAILABLE. "
                            + "An item in any other status becomes BLOCKED.", "");
                }
                default -> { return operation; }
            }

            boolean write = switch (method) {
                case "approveItem", "rejectItem", "toggleItemBlockedStatus" -> true;
                default -> false;
            };
            SecurityRequirement security = new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN);
            if (write) {
                security.addList(OpenApiConfiguration.CSRF_TOKEN);
                operation.setDescription("Requires ROLE_ADMIN. Execute GET /auth/csrf before this request.");
            } else {
                operation.setDescription("Requires ROLE_ADMIN.");
            }
            operation.setTags(List.of(ADMINISTRATION));
            operation.setSecurity(List.of(security));
            operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                    "Preferred language for rejection labels and error messages. Defaults to English."));
            addError(operation, "401", "AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required.");
            addError(operation, "403", write
                    ? "FORBIDDEN. The authenticated user lacks ROLE_ADMIN or the CSRF token is missing or invalid."
                    : "FORBIDDEN. The authenticated user lacks ROLE_ADMIN.");
            addError(operation, "429", "RATE_LIMIT_EXCEEDED. The request limit was exceeded.");
            addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be completed.");
            return operation;
        };
    }

    private void documentSearch(Operation operation) {
        operation.setSummary("Search items");
        List<Parameter> parameters = new ArrayList<>();
        parameters.add(new QueryParameter().name("name")
                .description("Case-insensitive match within the item name.").schema(new StringSchema()));
        parameters.add(new QueryParameter().name("status").description("Filter by item status. Defaults to all statuses.")
                .schema(new StringSchema()._enum(Arrays.stream(ItemStatus.values()).map(ItemStatus::name).toList())));
        parameters.addAll(pageParameters());
        operation.setParameters(parameters);
        operation.getResponses().get("200").setDescription("A page of matching item summaries.");
        addError(operation, "400", "ILLEGAL_ENUMERATION. The supplied status is invalid.");
    }

    private List<Parameter> pageParameters() {
        return new ArrayList<>(List.of(
                new QueryParameter().name("page").description("Zero-based page index.")
                        .schema(new IntegerSchema()._default(0)),
                new QueryParameter().name("size").description("Number of items per page.")
                        .schema(new IntegerSchema()._default(20)),
                new QueryParameter().name("sort").description(
                                "Sort by property and direction. Repeat the parameter to add sort criteria.")
                        .schema(new ArraySchema().items(new StringSchema())).example(List.of("createdAt,desc"))));
    }

    private void documentModeration(Operation operation, String result, String analysisConflict) {
        operation.getParameters().stream()
                .filter(parameter -> "path".equals(parameter.getIn()) && "itemId".equals(parameter.getName()))
                .findFirst().orElseThrow().setDescription("ID of the item to moderate.");
        operation.getResponses().addApiResponse("200", new ApiResponse()
                .description(result + " The response body is empty."));
        addError(operation, "404", "ITEM_NOT_FOUND. The item does not exist.");
        addError(operation, "409", analysisConflict
                + "OPTIMISTIC_LOCK if a concurrent change prevents the update.");
    }

    private void addError(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(OpenApiConfiguration.apiErrorSchema()))));
    }
}
