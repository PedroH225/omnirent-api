package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.List;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.address.AddressController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class AddressOpenApiConfiguration {

    @Bean
    OperationCustomizer addressOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != AddressController.class) {
                return operation;
            }

            String method = handler.getMethod().getName();
            switch (method) {
                case "findById" -> {
                    describe(operation, "Get an address by ID", "The address entity.");
                    describeId(operation, "id");
                    addError(operation, "404", "ADDRESS_NOT_FOUND. The address does not exist.");
                }
                case "findUserAdresses" -> describe(operation, "List my addresses",
                        "Addresses belonging to the signed-in user. Returns an empty array when there are none.");
                case "addAddress" -> {
                    describe(operation, "Create an address", "The address created for the signed-in user.");
                    operation.getRequestBody().setDescription("Address fields. Omit id when creating an address.");
                    addError(operation, "404", "USER_NOT_FOUND. The signed-in user does not exist.");
                    addValidationError(operation);
                }
                case "updateAddress" -> {
                    describe(operation, "Update an address", "The updated address.");
                    operation.getRequestBody().setDescription("Supply the existing address id and all required address fields.");
                    MediaType body = operation.getRequestBody().getContent().get(JSON);
                    body.setSchema(new ComposedSchema().addAllOfItem(body.getSchema())
                            .addAllOfItem(new ObjectSchema().addRequiredItem("id")));
                    addError(operation, "404", "ADDRESS_NOT_FOUND. The address does not exist.");
                    addValidationError(operation);
                }
                case "deleteAddress" -> {
                    operation.setSummary("Delete an address");
                    describeId(operation, "addressId");
                    operation.getResponses().addApiResponse("200", new ApiResponse()
                            .description("Address deleted. The response body is empty."));
                    addError(operation, "404", "ADDRESS_NOT_FOUND. The address does not exist.");
                    addError(operation, "409", "ADDRESS_IN_USE. An item references this address.");
                }
                default -> { return operation; }
            }

            operation.setTags(List.of("Addresses"));
            SecurityRequirement security = new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN);
            if (method.equals("addAddress") || method.equals("updateAddress") || method.equals("deleteAddress")) {
                security.addList(OpenApiConfiguration.CSRF_TOKEN);
                operation.setDescription("Sign in and execute GET /auth/csrf before this request.");
                addError(operation, "403", "FORBIDDEN. The CSRF token is missing or invalid.");
            }
            operation.setSecurity(List.of(security));
            addError(operation, "401", "AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required.");
            addError(operation, "429", "RATE_LIMIT_EXCEEDED. The request limit was exceeded.");
            addError(operation, "500", "INTERNAL_SERVER_ERROR. The request could not be completed.");
            return operation;
        };
    }

    private void describe(Operation operation, String summary, String response) {
        operation.setSummary(summary);
        operation.getResponses().get("200").setDescription(response);
    }

    private void describeId(Operation operation, String name) {
        operation.getParameters().stream()
                .filter(parameter -> "path".equals(parameter.getIn()) && name.equals(parameter.getName()))
                .findFirst().orElseThrow().setDescription("Address identifier.");
    }

    private void addValidationError(Operation operation) {
        operation.getResponses().addApiResponse("409", error("VALIDATION_ERROR. One or more address fields failed validation.",
                new Schema<>().$ref("#/components/schemas/ValidationErrorResponse")));
    }

    private void addError(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, error(description, OpenApiConfiguration.apiErrorSchema()));
    }

    private ApiResponse error(String description, Schema<?> schema) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(schema)));
    }
}
