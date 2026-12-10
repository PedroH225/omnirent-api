package br.com.omnirent.address;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import br.com.omnirent.config.openapi.AddressOpenApiConfiguration;
import br.com.omnirent.config.openapi.OpenApiConfiguration;

@SpringBootTest(classes = AddressOpenApiTest.TestApplication.class,
        properties = "spring.config.location=optional:classpath:/openapi-contract-test.properties")
@AutoConfigureMockMvc(addFilters = false)
class AddressOpenApiTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AddressService addressService;

    @Test
    void documentsAddressReads() throws Exception {
        String lookup = "$.paths['/address/find/{id}'].get";
        String list = "$.paths['/address/user'].get";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths.length()").value(4))
                .andExpect(jsonPath(lookup + ".parameters[0].name").value("id"))
                .andExpect(jsonPath(lookup + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(lookup + ".security[0].csrfToken").doesNotExist())
                .andExpect(jsonPath(lookup + ".responses['200'].content.*.schema['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/Address")))
                .andExpect(jsonPath(lookup + ".responses['404'].description").value(containsString("ADDRESS_NOT_FOUND")))
                .andExpect(jsonPath(list + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(list + ".responses['200'].content.*.schema.items['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/AddressResponseDTO")));
    }

    @Test
    void documentsAddressWrites() throws Exception {
        String create = "$.paths['/address'].post";
        String update = "$.paths['/address'].put";
        String delete = "$.paths['/address/{addressId}'].delete";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(create + ".requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/AddressRequestDTO"))
                .andExpect(jsonPath(create + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(create + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(create + ".responses['409'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ValidationErrorResponse"))
                .andExpect(jsonPath(update + ".requestBody.content['application/json'].schema.allOf[1].required[0]").value("id"))
                .andExpect(jsonPath(update + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(update + ".responses['404'].description").value(containsString("ADDRESS_NOT_FOUND")))
                .andExpect(jsonPath(delete + ".parameters[0].name").value("addressId"))
                .andExpect(jsonPath(delete + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(delete + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(delete + ".responses['200'].content").doesNotExist())
                .andExpect(jsonPath(delete + ".responses['409'].description").value(containsString("ADDRESS_IN_USE")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @Import({AddressController.class, OpenApiConfiguration.class, AddressOpenApiConfiguration.class})
    static class TestApplication {
    }
}
