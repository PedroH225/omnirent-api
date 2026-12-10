package br.com.omnirent.category;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import br.com.omnirent.config.openapi.CategoryOpenApiConfiguration;
import br.com.omnirent.config.openapi.OpenApiConfiguration;
import br.com.omnirent.payment.PaymentController;
import br.com.omnirent.payment.PaymentService;

@SpringBootTest(classes = CategoryOpenApiTest.TestApplication.class, properties = {
        "spring.config.location=optional:classpath:/openapi-contract-test.properties"
})
@AutoConfigureMockMvc(addFilters = false)
class CategoryOpenApiTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private PaymentService paymentService;

    @Test
    void publishesOnlyTheCategoryContract() throws Exception {
        String list = "$.paths['/category/findAll'].get";
        String category = "$.paths['/category/find/{id}'].get";
        String subcategory = "$.paths['/category/findSub/{id}'].get";
        String byName = "$.paths['/category/findSubsByCategory/{categoryName}'].get";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths.length()").value(5))
                .andExpect(jsonPath("$.paths['/payment/history/{rentalId}']").doesNotExist())
                .andExpect(jsonPath("$.components.securitySchemes.accessToken.in").value("cookie"))
                .andExpect(jsonPath("$.components.securitySchemes.accessToken.name").value("access_token"))
                .andExpect(jsonPath(list + ".security").isEmpty())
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
    void servesSwaggerUi() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @Import({CategoryController.class, PaymentController.class, OpenApiConfiguration.class,
            CategoryOpenApiConfiguration.class})
    static class TestApplication {
    }
}
