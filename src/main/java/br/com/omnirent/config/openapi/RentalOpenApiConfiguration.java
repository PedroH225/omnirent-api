package br.com.omnirent.config.openapi;

import static br.com.omnirent.config.openapi.OpenApiConfiguration.JSON;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Pageable;

import br.com.omnirent.rental.RentalController;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;

@Configuration(proxyBeanMethods = false)
public class RentalOpenApiConfiguration {

    private static final String CHECK_OPERATIONAL_STATUS =
            " Use GET /rental/find/operational/{rentalId} to check the current status.";

    @Bean
    OperationCustomizer rentalOperations() {
        return (operation, handler) -> {
            if (handler.getBeanType() != RentalController.class) {
                return operation;
            }

            String method = handler.getMethod().getName();
            boolean ownerList = method.equals("findUserRentals")
                    && handler.getMethod().getParameterTypes()[0] == Pageable.class;
            boolean renterList = method.equals("findUserRented");
            boolean operational = method.equals("findUserRentals") && !ownerList;
            boolean enums = method.equals("getEnums");
            boolean addRent = method.equals("addRent");
            boolean inUse = method.equals("markInUse");
            StatusChange statusChange = switch (method) {
                case "startPreparing" -> new StatusChange("Start preparing a rental", "item owner", "CONFIRMED", "PREPARING");
                case "ship" -> new StatusChange("Mark a rental as shipped", "item owner", "PREPARING", "SHIPPED");
                case "markInUse" -> new StatusChange("Mark a rental as in use", "item owner or renter", "SHIPPED", "IN_USE");
                case "requestReturn" -> new StatusChange("Request a rental return", "renter", "IN_USE", "RETURN_REQUESTED");
                case "markReturnShipped" -> new StatusChange("Mark a rental return as shipped", "renter",
                        "RETURN_REQUESTED", "RETURN_SHIPPED");
                case "markReturned" -> new StatusChange("Confirm a rental was returned", "item owner",
                        "RETURN_SHIPPED", "RETURNED");
                case "cancel" -> new StatusChange("Cancel a rental", "item owner or renter",
                        "CREATED or CONFIRMED", "CANCELLED");
                default -> null;
            };
            if (!operational && !ownerList && !renterList && !enums && !addRent
                    && !method.equals("findById") && statusChange == null) {
                return operation;
            }

            operation.setTags(List.of("Rentals"));
            operation.setSummary(statusChange != null ? statusChange.summary() : switch (method) {
                case "addRent" -> "Create a rental";
                case "getEnums" -> "List rental periods and statuses";
                case "findUserRentals" -> ownerList ? "List rentals of your items" : "Get rental operational details";
                case "findUserRented" -> "List items you've rented";
                default -> "Get a rental by ID";
            });
            SecurityRequirement security = new SecurityRequirement().addList(OpenApiConfiguration.ACCESS_TOKEN);
            if (addRent) {
                operation.setDescription("Sign in and execute GET /auth/csrf before creating a rental. "
                        + "Creation starts Stripe checkout preparation asynchronously. Use the returned rental ID with "
                        + "GET /payment/checkout/rental/{rentalId} to retrieve the checkout URL. "
                        + "The lookup can return PAYMENT_NOT_FOUND while payment is being prepared.");
                security.addList(OpenApiConfiguration.CSRF_TOKEN);
                documentCreation(operation);
            } else if (statusChange != null) {
                security.addList(OpenApiConfiguration.CSRF_TOKEN);
                documentStatusChange(operation, statusChange, inUse);
                if (inUse) {
                    documentInUse(operation);
                } else if (method.equals("cancel")) {
                    documentCancellation(operation);
                } else if (method.equals("markReturned")) {
                    operation.setDescription(operation.getDescription()
                            + " Confirming the return sets the item to UNAVAILABLE, or BLOCKED if the owner is banned."
                            + CHECK_OPERATIONAL_STATUS);
                    documentAvailabilityErrors(operation, statusChange.from(),
                            " This also applies if the scheduler already marked the rental RETURNED.");
                } else if (method.equals("ship")) {
                    operation.setDescription(operation.getDescription()
                            + " If the rental stays SHIPPED for at least one hour, the next scheduler run "
                            + "moves it to IN_USE and sets the rental dates.");
                } else if (method.equals("markReturnShipped")) {
                    operation.setDescription(operation.getDescription()
                            + " If the rental stays RETURN_SHIPPED for at least one hour, the next scheduler run "
                            + "moves it to RETURNED and recalculates item availability.");
                }
            } else {
                operation.setDescription((enums ? "Anonymous access is allowed. " : "Sign in to access rental information. ")
                        + "This GET request does not require a CSRF token.");
            }
            operation.setSecurity(enums ? List.of() : List.of(security));
            if (ownerList || renterList) {
                operation.setParameters(new ArrayList<>(List.of(
                        new QueryParameter().name("page").description("Zero-based page index.")
                                .schema(new IntegerSchema()._default(0)),
                        new QueryParameter().name("size").description("Number of rentals per page.")
                                .schema(new IntegerSchema()._default(20)),
                        new QueryParameter().name("sort").description(
                                        "Sort by property and direction. Repeat the parameter to add sort criteria.")
                                .schema(new ArraySchema().items(new StringSchema())).example(List.of("createdAt,desc")))));
                operation.getResponses().addApiResponse("404",
                        error("USER_NOT_FOUND. The signed-in user does not exist."));
            } else if (!enums && !addRent && statusChange == null) {
                String pathParameter = operational ? "rentalId" : "id";
                operation.getParameters().stream()
                        .filter(parameter -> "path".equals(parameter.getIn()) && pathParameter.equals(parameter.getName()))
                        .findFirst().orElseThrow().setDescription("Rental identifier.");
                operation.getResponses().addApiResponse("404",
                        error("RENTAL_NOT_FOUND. The rental does not exist."));
            }
            operation.addParametersItem(OpenApiConfiguration.acceptLanguageHeader(
                    operational || (statusChange != null && !inUse)
                            ? "Preferred language for error messages. Defaults to English."
                            : "Preferred language for labels and error messages. Defaults to English."));
            if (statusChange == null) {
                operation.getResponses().get("200").setDescription(switch (method) {
                    case "addRent" -> "The created rental, initially in CREATED status, with the calculated final price, "
                            + "item and address snapshots, and localized labels. Start and end dates are set when the rental enters IN_USE.";
                    case "getEnums" -> "Rental periods and statuses as options with stable codes and localized labels.";
                    case "findUserRentals" -> ownerList
                            ? "A page of rentals for items owned by the signed-in user, with localized labels."
                            : "The rental status, start and end dates, and last update timestamp.";
                    case "findUserRented" -> "A page of rentals where the signed-in user is the renter, with localized labels.";
                    default -> "Rental details including dates, final price, renter and owner, item and address snapshots, "
                            + "and localized status and period labels.";
                });
            }
            operation.getResponses().addApiResponse("401",
                    error(enums ? "INVALID_TOKEN. The supplied login cookie is invalid or expired."
                            : "AUTHENTICATION_REQUIRED or INVALID_TOKEN. A valid login cookie is required."));
            operation.getResponses().addApiResponse("429",
                    error("RATE_LIMIT_EXCEEDED. The request limit was exceeded."));
            operation.getResponses().addApiResponse("500",
                    error("INTERNAL_SERVER_ERROR. The request could not be completed."));
            return operation;
        };
    }

    private void documentStatusChange(Operation operation, StatusChange change, boolean returnsRental) {
        operation.setDescription("Only the " + change.actor() + " can move this rental from "
                + change.from() + " to " + change.to() + ". Execute GET /auth/csrf before this request.");
        operation.getParameters().stream()
                .filter(parameter -> "path".equals(parameter.getIn()) && "rentId".equals(parameter.getName()))
                .findFirst().orElseThrow().setDescription("Rental identifier.");
        if (!returnsRental) {
            operation.getResponses().addApiResponse("200", new ApiResponse()
                    .description("Rental status changed to " + change.to() + ". The response body is empty."));
        }
        operation.getResponses().addApiResponse("403", error(
                "FORBIDDEN if the CSRF token is missing or invalid. RENTAL_OPERATION_FORBIDDEN if the signed-in user "
                        + "is not the " + change.actor() + "."));
        operation.getResponses().addApiResponse("404",
                error("RENTAL_NOT_FOUND. The rental does not exist."));
        operation.getResponses().addApiResponse("409",
                error("ILLEGAL_RENTAL_STATE_TRANSITION. The rental must be in " + change.from() + " status."));
    }

    private void documentInUse(Operation operation) {
        operation.setDescription(operation.getDescription()
                + " The rental starts at the time of the request and ends one rental period later."
                + CHECK_OPERATIONAL_STATUS);
        operation.getResponses().get("200").setDescription(
                "The updated rental with IN_USE status, the calculated start and end dates, and localized labels.");
        operation.getResponses().addApiResponse("403", error(
                "FORBIDDEN if the rental is LATE or the CSRF token is missing or invalid. "
                        + "RENTAL_OPERATION_FORBIDDEN if the signed-in user is neither the item owner nor the renter."));
        operation.getResponses().addApiResponse("409", error(
                "ILLEGAL_RENTAL_STATE_TRANSITION. The rental must be in SHIPPED status. "
                        + "This also applies if the scheduler already moved it to IN_USE."));
    }

    private void documentCancellation(Operation operation) {
        operation.setDescription(operation.getDescription()
                + " Cancellation records the cancellation time and makes the item AVAILABLE, or BLOCKED if the owner is banned. "
                + "Payment is handled asynchronously. Cancelling a CREATED rental triggers payment cancellation. "
                + "Cancelling a CONFIRMED rental requests a refund.");
        documentAvailabilityErrors(operation, "CREATED or CONFIRMED", "");
    }

    private void documentAvailabilityErrors(Operation operation, String allowedStatuses, String transitionDetail) {
        operation.getResponses().addApiResponse("404", error(
                "RENTAL_NOT_FOUND if the rental does not exist. ITEM_NOT_FOUND if the associated item does not exist."));
        operation.getResponses().addApiResponse("409", error(
                "ILLEGAL_RENTAL_STATE_TRANSITION if the rental is outside the allowed status: " + allowedStatuses + "."
                        + transitionDetail + " OPTIMISTIC_LOCK if a concurrent item update prevents the availability change."));
    }

    private record StatusChange(String summary, String actor, String from, String to) {}

    private void documentCreation(Operation operation) {
        operation.getRequestBody().setDescription(
                "Supply the ID of an available item owned by someone else and a rental period code from GET /rental/enums.");
        MediaType body = operation.getRequestBody().getContent().get(JSON);
        body.setSchema(new ComposedSchema().addAllOfItem(body.getSchema())
                .addAllOfItem(new ObjectSchema().addRequiredItem("itemId").addRequiredItem("rentalPeriod")));
        body.setExample(Map.of("itemId", "your-item-id", "rentalPeriod", "DAILY"));
        operation.getResponses().addApiResponse("400",
                error("ILLEGAL_ENUMERATION. The rental period code is invalid."));
        operation.getResponses().addApiResponse("403", error(
                "FORBIDDEN if the CSRF token is missing or invalid. ITEM_BLOCKED if the item is blocked. "
                        + "INVALID_STATUS_TRANSITION if the item cannot move to RENTED."));
        operation.getResponses().addApiResponse("404",
                error("USER_NOT_FOUND if the signed-in user does not exist. ITEM_NOT_FOUND if the item does not exist."));
        operation.getResponses().addApiResponse("409", error(
                "OWNER_CANNOT_RENT_OWN_ITEM if you own the item. RENTAL_CREATION_COOLDOWN if a recent "
                        + "cancelled or expired rental for the same item triggers the 30-minute cooldown. "
                        + "OPTIMISTIC_LOCK if a concurrent item update prevents the rental."));
    }

    private ApiResponse error(String description) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType(JSON, new MediaType().schema(OpenApiConfiguration.apiErrorSchema())));
    }
}
