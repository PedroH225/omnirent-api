package br.com.omnirent.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.omnirent.config.openapi.AuthenticationOpenApiConfiguration;
import br.com.omnirent.config.openapi.CategoryOpenApiConfiguration;
import br.com.omnirent.config.openapi.OpenApiConfiguration;
import br.com.omnirent.config.openapi.PaymentOpenApiConfiguration;
import br.com.omnirent.payment.PaymentController;
import br.com.omnirent.payment.PaymentService;
import br.com.omnirent.security.auth.AuthenticationController;
import br.com.omnirent.security.auth.AuthenticationService;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(classes = CategoryOpenApiTest.TestApplication.class, properties = {
        "spring.config.location=optional:classpath:/openapi-contract-test.properties"
})
@AutoConfigureMockMvc(addFilters = false)
class CategoryOpenApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private AuthenticationService authenticationService;

    @Test
    void publishesTheCategoryContractWithoutUnrelatedControllers() throws Exception {
        String list = "$.paths['/category/findAll'].get";
        String category = "$.paths['/category/find/{id}'].get";
        String subcategory = "$.paths['/category/findSub/{id}'].get";
        String byName = "$.paths['/category/findSubsByCategory/{categoryName}'].get";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths.length()").value(11))
                .andExpect(jsonPath("$.paths['/payment/checkout/rental/{rentalId}'].get.tags[0]").value("Payments"))
                .andExpect(jsonPath("$.paths['/payment/checkout/rental/{rentalId}'].get.security[0].accessToken").isArray())
                .andExpect(jsonPath("$.components.securitySchemes.accessToken.in").value("cookie"))
                .andExpect(jsonPath("$.components.securitySchemes.accessToken.name").value("access_token"))
                .andExpect(jsonPath(list + ".security").isEmpty())
                .andExpect(jsonPath(list + ".parameters[?(@.name == 'Accept-Language')].schema.enum[*]")
                        .value(containsInAnyOrder("pt-BR", "en-US")))
                .andExpect(jsonPath(list + ".responses['200'].content.*.schema.items['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/CategoryResponseDTO")))
                .andExpect(jsonPath("$.components.schemas.CategoryResponseDTO.properties.subCategories.items['$ref']")
                        .value("#/components/schemas/SubCategoryResDTO"))
                .andExpect(jsonPath("$.components.schemas.SubCategoryResDTO.properties.messageKey").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ApiErrorResponse.properties.errorCode.type").value("string"))
                .andExpect(jsonPath(category + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(category + ".parameters[?(@.in == 'path')].name").value(containsInAnyOrder("id")))
                .andExpect(jsonPath(category + ".parameters[?(@.in == 'path')].required").value(containsInAnyOrder(true)))
                .andExpect(jsonPath(category + ".responses['401'].description").value(containsString("AUTHENTICATION_REQUIRED")))
                .andExpect(jsonPath(category + ".responses['404'].description").value(containsString("CATEGORY_NOT_FOUND")))
                .andExpect(jsonPath(category + ".responses['404'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath(subcategory + ".responses['404'].description").value(containsString("SUBCATEGORY_NOT_FOUND")))
                .andExpect(jsonPath(byName + ".parameters[?(@.in == 'path')].name").value(containsInAnyOrder("categoryName")))
                .andExpect(jsonPath(byName + ".responses['200'].description").value(containsString("empty array")))
                .andExpect(jsonPath(byName + ".responses['404']").doesNotExist());
    }

    @Test
    void documentsPaymentHistoryBodiesByAction() throws Exception {
        String entries = "$.paths['/payment/history/{rentalId}'].get.responses['200']"
                + ".content['application/json'].schema.items.oneOf";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(entries + "[*].properties.action.enum[0]").value(containsInAnyOrder(
                        "PAYMENT_CREATED", "PAYMENT_REINITIALIZED", "PAYMENT_STATUS_CHANGED", "PAYMENT_CONFIRMED")))
                .andExpect(jsonPath(entries + "[0].properties.current['$ref']")
                        .value("#/components/schemas/PaymentCreatedResponse"))
                .andExpect(jsonPath(entries + "[0].properties.previous.type").value("null"))
                .andExpect(jsonPath(entries + "[1].properties.previous['$ref']")
                        .value("#/components/schemas/PaymentCreatedResponse"))
                .andExpect(jsonPath(entries + "[2].properties.current['$ref']")
                        .value("#/components/schemas/PaymentStatusChangeResponse"))
                .andExpect(jsonPath(entries + "[3].properties.previous['$ref']")
                        .value("#/components/schemas/PaymentConfirmedResponse"))
                .andExpect(jsonPath("$.components.schemas.PaymentConfirmedResponse.properties.paidAt.type")
                        .value(containsInAnyOrder("string", "null")));
    }

    @Test
    void listsCsrfFirstAndExplainsWhenToRunIt() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[*].name").value(contains("Authentication", "Categories", "Payments")))
                .andExpect(jsonPath("$.tags[?(@.name == 'Authentication')].description")
                        .value(containsInAnyOrder(containsString("Run **GET /auth/csrf** first"))))
                .andExpect(result -> {
                    var paths = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("paths");
                    assertThat(paths.properties().iterator().next().getKey()).isEqualTo("/auth/csrf");
                });
    }

    @Test
    void documentsAuthenticationCookiesCsrfAndErrors() throws Exception {
        String csrf = "$.paths['/auth/csrf'].get";
        String register = "$.paths['/auth/register'].post";
        String login = "$.paths['/auth/login'].post";
        String logout = "$.paths['/auth/logout'].patch";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.csrfToken.in").value("header"))
                .andExpect(jsonPath("$.components.securitySchemes.csrfToken.name").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath(csrf + ".parameters").doesNotExist())
                .andExpect(jsonPath(csrf + ".security").isEmpty())
                .andExpect(jsonPath(csrf + ".responses['200'].content.*.schema['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/CsrfToken")))
                .andExpect(jsonPath("$.components.schemas.CsrfToken.properties.token.type").value("string"))
                .andExpect(jsonPath(csrf + ".responses['200'].headers['Set-Cookie']").exists())
                .andExpect(jsonPath(register + ".requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/RegisterDTO"))
                .andExpect(jsonPath("$.components.schemas.RegisterDTO.properties.birthDate.format").value("date"))
                .andExpect(jsonPath("$.components.schemas.RegisterDTO.properties.birthDate.example").value("1990-01-01"))
                .andExpect(jsonPath("$.components.schemas.RegisterDTO.properties.email.example").value("user@example.com"))
                .andExpect(jsonPath("$.components.schemas.RegisterDTO.properties.password.example").value("ExamplePassword42"))
                .andExpect(jsonPath("$.components.schemas.RegisterDTO.properties.repeatedPassword.example").value("ExamplePassword42"))
                .andExpect(jsonPath(register + ".parameters[*].name")
                        .value(containsInAnyOrder("Accept-Language", "Timezone")))
                .andExpect(jsonPath(register + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(register + ".parameters[?(@.name == 'Accept-Language')].schema.enum[*]")
                        .value(containsInAnyOrder("pt-BR", "en-US")))
                .andExpect(jsonPath(register + ".responses['200'].content").doesNotExist())
                .andExpect(jsonPath(register + ".responses['409'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ValidationErrorResponse"))
                .andExpect(jsonPath("$.components.schemas.ValidationErrorResponse.properties.fields.type").value("array"))
                .andExpect(jsonPath("$.components.schemas.ValidationErrorResponse.properties.fields.items['$ref']")
                        .value("#/components/schemas/FieldErrorResponse"))
                .andExpect(jsonPath("$.components.schemas.FieldErrorResponse.properties.field.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.FieldErrorResponse.properties.message.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.FieldErrorResponse.properties.priority").doesNotExist())
                .andExpect(jsonPath(login + ".requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/LoginDTO"))
                .andExpect(jsonPath("$.components.schemas.LoginDTO.properties.email.example").value("user@example.com"))
                .andExpect(jsonPath("$.components.schemas.LoginDTO.properties.password.example").value("ExamplePassword42"))
                .andExpect(jsonPath(login + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(login + ".security[0].accessToken").doesNotExist())
                .andExpect(jsonPath(login + ".parameters").doesNotExist())
                .andExpect(jsonPath(login + ".responses['200'].headers['Set-Cookie'].description").value(containsString("HttpOnly")))
                .andExpect(jsonPath(login + ".responses['200'].content").doesNotExist())
                .andExpect(jsonPath(login + ".responses['401'].description").value(containsString("INVALID_CREDENTIALS")))
                .andExpect(jsonPath(login + ".responses['403'].description").value(containsString("FORBIDDEN")))
                .andExpect(jsonPath(logout + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(logout + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(logout + ".responses['200'].headers['Set-Cookie'].description").value(containsString("Expires")))
                .andExpect(jsonPath(logout + ".responses['409'].description").value(containsString("OPTIMISTIC_LOCK")));
    }

    @Test
    void servesSwaggerUi() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/swagger-initializer.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("X-XSRF-TOKEN")));
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @Import({CategoryController.class, AuthenticationController.class, PaymentController.class, OpenApiConfiguration.class,
            CategoryOpenApiConfiguration.class, AuthenticationOpenApiConfiguration.class, PaymentOpenApiConfiguration.class})
    static class TestApplication {
    }
}
