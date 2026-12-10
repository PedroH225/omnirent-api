package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.List;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.payment.PaymentController;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class PaymentOpenApiConfiguration {

    @Bean
    OperationCustomizer paymentOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != PaymentController.class
                    || !handler.getMethod().getName().equals("findCheckout")) {
                return operation;
            }

            operation.setTags(List.of("Payments"));
            operation.setSummary("Get the checkout URL for a rental");
            operation.setDescription("Sign in and use the rental ID returned by POST /rental. "
                    + "Checkout is prepared asynchronously. This GET request does not require a CSRF token.");
            operation.setSecurity(List.of(new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN)));
            operation.getParameters().stream()
                    .filter(parameter -> "path".equals(parameter.getIn()) && "rentalId".equals(parameter.getName()))
                    .findFirst().orElseThrow().setDescription("Rental identifier returned when the rental was created.");
            operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                    "Preferred language for error messages. Defaults to English."));
            operation.getResponses().get("200").setDescription(
                    "The rental ID, Stripe checkout URL, payment status, and payment creation timestamp in the now field.");
            operation.getResponses().addApiResponse("401",
                    error("AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required."));
            operation.getResponses().addApiResponse("404",
                    error("PAYMENT_NOT_FOUND. No payment record exists for this rental yet."));
            operation.getResponses().addApiResponse("429",
                    error("RATE_LIMIT_EXCEEDED. The request limit was exceeded."));
            operation.getResponses().addApiResponse("500",
                    error("INTERNAL_SERVER_ERROR. The request could not be completed."));
            return operation;
        };
    }

    private ApiResponse error(String description) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(OpenApiConfiguration.apiErrorSchema())));
    }
}
