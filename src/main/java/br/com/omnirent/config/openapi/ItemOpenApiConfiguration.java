package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.common.enums.ItemCondition;
import br.com.omnirent.item.ItemController;
import br.com.omnirent.item.dto.ItemFeedSort;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class ItemOpenApiConfiguration {

    @Bean
    OperationCustomizer itemOperations() {
        return (operation, handlerMethod) -> {
            if (handlerMethod.getBeanType() != ItemController.class) {
                return operation;
            }

            String method = handlerMethod.getMethod().getName();
            switch (method) {
                case "addItem" -> describeAddItem(operation);
                case "updateItem" -> describeUpdateItem(operation);
                case "changeAvailability" -> describeAvailabilityChange(operation);
                case "getItemFeed" -> describeItemFeed(operation);
                case "updateItemAddress" -> {
                    operation.setSummary("Change an item's pickup address");
                    pathParameter(operation, "addressId")
                            .setDescription("ID of the new pickup address belonging to the signed-in user.");
                    describeReassignment(operation, "Pickup address",
                            "ADDRESS_NOT_FOUND if the pickup address does not exist for the signed-in user.");
                }
                case "updateItemSubCategory" -> {
                    operation.setSummary("Change an item's subcategory");
                    Parameter subCategoryId = pathParameter(operation, "subCategoryId");
                    subCategoryId.setDescription("ID of the new subcategory. The example uses TRIPOD.");
                    subCategoryId.setExample("47c5e3d5-5e5e-4bc2-a5b0-214f5835939b");
                    describeReassignment(operation, "Subcategory",
                            "SUBCATEGORY_NOT_FOUND if the requested subcategory does not exist.");
                }
                case "findOwnerItems" -> {
                    operation.setSummary("List the signed-in user's items");
                    operation.setParameters(new ArrayList<>(List.of(
                            new QueryParameter().name("page").description("Zero-based page index.")
                                    .schema(new IntegerSchema()._default(0)),
                            new QueryParameter().name("size").description("Number of items per page.")
                                    .schema(new IntegerSchema()._default(20)),
                            new QueryParameter().name("sort")
                                    .description("Sort criteria in property,direction format. Repeat to sort by multiple properties.")
                                    .schema(new ArraySchema().items(new StringSchema())))));
                    operation.getResponses().get("200").setDescription(
                            "A page of items owned by the signed-in user, with localized labels. "
                                    + "The page is empty when no items match.");
                    operation.getResponses().addApiResponse("404",
                            error("USER_NOT_FOUND: The signed-in user does not exist."));
                }
                case "getEnums" -> {
                    operation.setSummary("List item conditions and statuses");
                    operation.getResponses().get("200").setDescription(
                            "Item conditions and statuses as options with stable codes and localized labels.");
                }
                case "getLastUpdate" -> {
                    operation.setSummary("Get an item's last update timestamp");
                    describeItemLookup(operation, "itemId");
                    operation.getResponses().get("200").setDescription(
                            "The item's last update timestamp in the updatedAt field.");
                }
                case "findById" -> {
                    operation.setSummary("Get an item by ID");
                    describeItemLookup(operation, "id");
                    operation.getResponses().get("200").setDescription(
                            "Item details including pricing, images, pickup address, owner, and localized labels.");
                }
                default -> { return operation; }
            }

            operation.setTags(List.of("Items"));
            boolean write = switch (method) {
                case "addItem", "updateItem", "updateItemAddress", "updateItemSubCategory", "changeAvailability" -> true;
                default -> false;
            };
            boolean userItems = method.equals("findOwnerItems");
            SecurityRequirement security = new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN);
            if (write) {
                security.addList(OpenApiConfiguration.CSRF_TOKEN);
                operation.setDescription("Sign in and execute GET /auth/csrf before this request.");
            } else {
                operation.setDescription((userItems ? "Sign in to list your own items. " : "Anonymous access is allowed. ")
                        + "This GET request does not require a CSRF token.");
            }
            operation.setSecurity(write || userItems ? List.of(security) : List.of());
            operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                    "Preferred language for labels and error messages. Defaults to English."));
            operation.getResponses().addApiResponse("401",
                    error(write ? "AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required."
                            : "INVALID_TOKEN: The supplied login cookie is invalid or expired."));
            operation.getResponses().addApiResponse("429",
                    error("RATE_LIMIT_EXCEEDED: The request limit was exceeded."));
            operation.getResponses().addApiResponse("500",
                    error("INTERNAL_SERVER_ERROR: An unexpected server error occurred."));
            return operation;
        };
    }

    private void describeAddItem(Operation operation) {
        operation.setSummary("Create an item");
        operation.getRequestBody().setDescription(
                "Omit id to create an item. Supply an existing subcategory ID and a pickup address ID "
                        + "belonging to the signed-in user. The example uses the CAMERA subcategory. "
                        + "Replace the example address ID with your own. "
                        + "GET /item/enums lists the accepted item condition codes.");
        operation.getRequestBody().getContent().get(JSON).setExample(Map.of(
                "name", "Mirrorless camera",
                "brand", "Sony",
                "model", "Alpha a6400",
                "description", "Includes a kit lens and battery.",
                "basePrice", 75,
                "itemCondition", "GOOD",
                "subCategoryId", "eba0769d-36fc-4d36-899f-65d12342d74e",
                "addressId", "your-pickup-address-id"));
        operation.getResponses().get("200").setDescription(
                "The created item with its generated ID, initial ANALISYS status, and localized labels.");
        operation.getResponses().addApiResponse("400",
                error("ILLEGAL_ENUMERATION. The item condition code is invalid."));
        operation.getResponses().addApiResponse("403",
                error("FORBIDDEN. The CSRF token is missing or invalid."));
        operation.getResponses().addApiResponse("404", error(
                "USER_NOT_FOUND, ADDRESS_NOT_FOUND, or SUBCATEGORY_NOT_FOUND. The signed-in user, "
                        + "an address belonging to that user, or the requested subcategory could not be found."));
        operation.getResponses().addApiResponse("409",
                error("VALIDATION_ERROR. One or more request fields failed validation.",
                        new Schema<>().$ref("#/components/schemas/ValidationErrorResponse")));
    }

    private void describeUpdateItem(Operation operation) {
        operation.setSummary("Update an item");
        operation.getRequestBody().setDescription(
                "Supply the ID of an item you own and its name, brand, model, base price, and condition. "
                        + "The description is optional. GET /item/enums lists the accepted item condition codes.");
        MediaType body = operation.getRequestBody().getContent().get(JSON);
        body.setSchema(new ComposedSchema().addAllOfItem(body.getSchema())
                .addAllOfItem(new ObjectSchema().addRequiredItem("id")));
        body.setExample(Map.of(
                "id", "your-item-id",
                "name", "Mirrorless camera",
                "brand", "Sony",
                "model", "Alpha a6400",
                "description", "Includes a kit lens and spare battery.",
                "basePrice", 80,
                "itemCondition", "GOOD"));
        operation.getResponses().get("200").setDescription("The updated item details.");
        operation.getResponses().addApiResponse("400",
                error("ILLEGAL_ENUMERATION. The item condition code is invalid."));
        operation.getResponses().addApiResponse("403", error(
                "FORBIDDEN if the CSRF token is missing or invalid. ITEM_OWNER_REQUIRED if the item "
                        + "belongs to another user. ITEM_BLOCKED if the item is blocked."));
        operation.getResponses().addApiResponse("404",
                error("ITEM_NOT_FOUND. The item does not exist."));
        operation.getResponses().addApiResponse("409", error(
                "VALIDATION_ERROR if a field fails validation. OPTIMISTIC_LOCK if the update conflicts "
                        + "with the item's current state.",
                new ComposedSchema()
                        .addAnyOfItem(OpenApiConfiguration.apiErrorSchema())
                        .addAnyOfItem(new Schema<>().$ref("#/components/schemas/ValidationErrorResponse"))));
    }

    private void describeItemFeed(Operation operation) {
        operation.setSummary("Browse available items");
        operation.setParameters(new ArrayList<>(List.of(
                new QueryParameter().name("name").description("Case-insensitive match within the item name.")
                        .schema(new StringSchema()).example("Canon"),
                new QueryParameter().name("category").description("Exact stored category name.")
                        .schema(new StringSchema()).example("AUDIOVISUAL"),
                new QueryParameter().name("subCategory").description("Exact stored subcategory name.")
                        .schema(new StringSchema()).example("CAMERA"),
                new QueryParameter().name("itemCondition").description("Filter by item condition code.")
                        .schema(new StringSchema()._enum(Arrays.stream(ItemCondition.values()).map(Enum::name).toList())),
                new QueryParameter().name("sort").description(
                        "NEWEST orders by creation date descending. PRICE_ASC and PRICE_DESC order by base price.")
                        .schema(new StringSchema()._enum(Arrays.stream(ItemFeedSort.values()).map(Enum::name).toList())
                                ._default(ItemFeedSort.NEWEST.name())),
                new QueryParameter().name("page").description("Zero-based page index.")
                        .schema(new IntegerSchema()._default(0)),
                new QueryParameter().name("size").description("Number of items per page.")
                        .schema(new IntegerSchema()._default(20)))));
        operation.getResponses().get("200").setDescription(
                "A page of available items from active owners, with localized condition labels. "
                        + "The page is empty when no items match the filters.");
        operation.getResponses().addApiResponse("400",
                error("ILLEGAL_ENUMERATION. The itemCondition or sort value is invalid."));
    }

    private void describeAvailabilityChange(Operation operation) {
        operation.setSummary("Toggle an item's availability");
        pathParameter(operation, "itemId").setDescription("ID of the item you own.");
        operation.getResponses().addApiResponse("200", new ApiResponse().description(
                "An AVAILABLE item becomes UNAVAILABLE, and an UNAVAILABLE item becomes AVAILABLE. "
                        + "The response body is empty."));
        operation.getResponses().addApiResponse("403", error(
                "FORBIDDEN if the CSRF token is missing or invalid. ITEM_OWNER_REQUIRED if the item "
                        + "belongs to another user. USER_BANNED if the owner is banned."));
        operation.getResponses().addApiResponse("404",
                error("ITEM_NOT_FOUND. The item does not exist."));
        operation.getResponses().addApiResponse("409", error(
                "CHANGE_AVAILABILITY_ERROR if the current status is outside AVAILABLE and UNAVAILABLE. "
                        + "OPTIMISTIC_LOCK if the change conflicts with the item's current state."));
    }

    private void describeReassignment(Operation operation, String field, String targetNotFound) {
        pathParameter(operation, "id").setDescription("ID of the item you own.");
        operation.getResponses().addApiResponse("200", new ApiResponse().description(
                field + " updated. If the requested ID is already assigned, the request also succeeds. "
                        + "The response body is empty."));
        operation.getResponses().addApiResponse("403", error(
                "FORBIDDEN if the CSRF token is missing or invalid. ITEM_OWNER_REQUIRED if the item "
                        + "belongs to another user. ITEM_BLOCKED if the item is blocked."));
        operation.getResponses().addApiResponse("404",
                error("ITEM_NOT_FOUND if the item does not exist. " + targetNotFound));
        operation.getResponses().addApiResponse("409",
                error("OPTIMISTIC_LOCK. The change conflicts with the item's current state."));
    }

    private void describeItemLookup(Operation operation, String parameterName) {
        pathParameter(operation, parameterName).setDescription("Item identifier.");
        operation.getResponses().addApiResponse("404",
                error("ITEM_NOT_FOUND: The item does not exist."));
    }

    private Parameter pathParameter(Operation operation, String name) {
        return operation.getParameters().stream()
                .filter(parameter -> "path".equals(parameter.getIn()) && name.equals(parameter.getName()))
                .findFirst().orElseThrow();
    }

    private ApiResponse error(String description) {
        return error(description, OpenApiConfiguration.apiErrorSchema());
    }

    private ApiResponse error(String description, Schema<?> schema) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(schema)));
    }
}
