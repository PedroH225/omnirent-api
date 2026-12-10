package br.com.omnirent.config.openapi;

import java.util.List;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.category.CategoryController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class CategoryOpenApiConfiguration {

    @Bean
    OperationCustomizer categoryOperations() {
        return (operation, handlerMethod) -> {
            if (handlerMethod.getBeanType() != CategoryController.class) {
                return operation;
            }

            String method = handlerMethod.getMethod().getName();
            switch (method) {
                case "findAll" -> describe(operation, "List categories",
                        "Categories with their nested subcategories.");
                case "findAllSub" -> describe(operation, "List subcategories", "All subcategories.");
                case "findById" -> {
                    describe(operation, "Get a category by ID", "The category with its nested subcategories.");
                    describePathParameter(operation, "id", "Category identifier.");
                    addError(operation, "404", "CATEGORY_NOT_FOUND: The category does not exist.");
                }
                case "findSubById" -> {
                    describe(operation, "Get a subcategory by ID", "The requested subcategory.");
                    describePathParameter(operation, "id", "Subcategory identifier.");
                    addError(operation, "404", "SUBCATEGORY_NOT_FOUND: The subcategory does not exist.");
                }
                case "findSubsByCategory" -> {
                    describe(operation, "List subcategories by category name",
                            "Matching subcategories. An unmatched category name returns an empty array.");
                    describePathParameter(operation, "categoryName", "Stored category name, such as the category's name field.");
                }
                default -> { return operation; }
            }

            boolean publicOperation = method.equals("findAll");
            operation.setSecurity(publicOperation ? List.of()
                    : List.of(new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN)));
            operation.setDescription((publicOperation ? "Anonymous access is allowed. "
                    : "An authenticated user is required. ") + "This GET request does not require a CSRF token.");
            operation.addParametersItem(new Parameter().in("header").name("Accept-Language")
                    .required(false).schema(new StringSchema()).example("en")
                    .description("Preferred language for labels and error messages. Defaults to English."));

            addError(operation, "401", publicOperation
                    ? "INVALID_TOKEN: The supplied login cookie is invalid or expired."
                    : "AUTHENTICATION_REQUIRED: A login cookie is required. INVALID_TOKEN: The cookie is invalid or expired.");
            addError(operation, "429", "RATE_LIMIT_EXCEEDED: The request limit was exceeded.");
            addError(operation, "500", "INTERNAL_SERVER_ERROR: An unexpected server error occurred.");
            return operation;
        };
    }

    private void describe(Operation operation, String summary, String successDescription) {
        operation.setTags(List.of("Categories"));
        operation.setSummary(summary);
        operation.getResponses().get("200").setDescription(successDescription);
    }

    private void describePathParameter(Operation operation, String name, String description) {
        operation.getParameters().stream()
                .filter(parameter -> "path".equals(parameter.getIn()) && name.equals(parameter.getName()))
                .findFirst().orElseThrow()
                .setDescription(description);
    }

    private void addError(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, new ApiResponse().description(description)
                .content(new Content().addMediaType("application/json",
                        new MediaType().schema(OpenApiConfiguration.apiErrorSchema()))));
    }
}
