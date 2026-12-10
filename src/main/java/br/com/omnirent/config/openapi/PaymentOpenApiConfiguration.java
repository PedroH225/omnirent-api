package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.omnirent.payment.PaymentController;
import br.com.omnirent.payment.dto.PaymentConfirmedResponse;
import br.com.omnirent.payment.dto.PaymentCreatedResponse;
import br.com.omnirent.payment.dto.PaymentStatusChangeResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.DateTimeSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class PaymentOpenApiConfiguration {

    @Bean
    OpenApiCustomizer paymentHistorySchema() {
        return openApi -> {
            PathItem history = openApi.getPaths() == null ? null : openApi.getPaths().get("/payment/history/{rentalId}");
            if (history == null || history.getGet() == null) {
                return;
            }

            boolean openApi31 = openApi.getOpenapi().startsWith("3.1");
            Components components = openApi.getComponents();
            ModelConverters converters = ModelConverters.getInstance(openApi31);
            for (Class<?> bodyType : List.of(PaymentCreatedResponse.class,
                    PaymentStatusChangeResponse.class, PaymentConfirmedResponse.class)) {
                converters.readAll(bodyType).forEach(components::addSchemas);
            }

            ObjectSchema nullValue = new ObjectSchema();
            DateTimeSchema paidAt = new DateTimeSchema();
            if (openApi31) {
                nullValue.setTypes(Set.of("null"));
                paidAt.setTypes(Set.of("string", "null"));
            } else {
                nullValue.setNullable(true);
                nullValue.setEnum(Collections.singletonList(null));
                paidAt.setNullable(true);
            }
            paidAt.setDescription("When payment was recorded as paid. May be null in the previous snapshot.");
            components.getSchemas().get(PaymentConfirmedResponse.class.getSimpleName()).addProperty("paidAt", paidAt);

            Schema<?> payment = schemaRef(PaymentCreatedResponse.class);
            Schema<?> status = schemaRef(PaymentStatusChangeResponse.class);
            Schema<?> confirmation = schemaRef(PaymentConfirmedResponse.class);
            Schema<?> entry = new ComposedSchema()
                    .addOneOfItem(historyEntry("PAYMENT_CREATED", payment, nullValue))
                    .addOneOfItem(historyEntry("PAYMENT_REINITIALIZED", payment, payment))
                    .addOneOfItem(historyEntry("PAYMENT_STATUS_CHANGED", status, status))
                    .addOneOfItem(historyEntry("PAYMENT_CONFIRMED", confirmation, confirmation));
            history.getGet().getResponses().get("200").setContent(
                    new Content().addMediaType(JSON, new MediaType().schema(new ArraySchema().items(entry))));
        };
    }

    @Bean
    OperationCustomizer paymentOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != PaymentController.class) {
                return operation;
            }

            String method = handler.getMethod().getName();
            boolean history = method.equals("getPaymentHistory");
            if (!history && !method.equals("findCheckout")) {
                return operation;
            }

            operation.setTags(List.of("Payments"));
            operation.setSummary(history ? "Get a rental's payment history" : "Get the checkout URL for a rental");
            operation.setDescription((history
                    ? "Sign in to view the payment audit history. Each entry's action determines the shape of current and previous. "
                    : "Sign in and use the rental ID returned by POST /rental. Checkout is prepared asynchronously. "
                            + "When the API successfully processes the Stripe payment confirmation webhook for a newly "
                            + "created rental, the payment becomes PAID and the rental moves from CREATED to CONFIRMED. "
                            + "Use GET /rental/find/operational/{rentalId} to check the rental status. ")
                    + "This GET request does not require a CSRF token.");
            operation.setSecurity(List.of(new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN)));
            operation.getParameters().stream()
                    .filter(parameter -> "path".equals(parameter.getIn()) && "rentalId".equals(parameter.getName()))
                    .findFirst().orElseThrow().setDescription("Rental identifier returned when the rental was created.");
            operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                    "Preferred language for error messages. Defaults to English."));
            operation.getResponses().get("200").setDescription(history
                    ? "Payment audit entries. Returns an empty array when the payment has no audit entries."
                    : "The rental ID, Stripe checkout URL, payment status, and payment creation timestamp in the now field.");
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

    private Schema<?> historyEntry(String action, Schema<?> current, Schema<?> previous) {
        return new ObjectSchema().title(action)
                .addProperty("action", new StringSchema()._enum(List.of(action)))
                .addProperty("actorId", new StringSchema().description("ID of the user or system actor."))
                .addProperty("current", current)
                .addProperty("previous", previous)
                .addProperty("occurredAt", new DateTimeSchema())
                .required(List.of("action", "actorId", "current", "previous", "occurredAt"));
    }

    private Schema<?> schemaRef(Class<?> bodyType) {
        return new Schema<>().$ref("#/components/schemas/" + bodyType.getSimpleName());
    }

    private ApiResponse error(String description) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(OpenApiConfiguration.apiErrorSchema())));
    }
}
