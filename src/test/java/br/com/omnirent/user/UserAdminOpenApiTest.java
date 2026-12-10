package br.com.omnirent.user;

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

import br.com.omnirent.config.openapi.OpenApiConfiguration;
import br.com.omnirent.config.openapi.UserAdminOpenApiConfiguration;

@SpringBootTest(classes = UserAdminOpenApiTest.TestApplication.class,
        properties = "spring.config.location=optional:classpath:/openapi-contract-test.properties")
@AutoConfigureMockMvc(addFilters = false)
class UserAdminOpenApiTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService userService;

    @Test
    void documentsAdminSearchAndBanToggle() throws Exception {
        String search = "$.paths['/admin/users'].get";
        String toggle = "$.paths['/admin/users/status/{id}'].patch";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths.length()").value(2))
                .andExpect(jsonPath(search + ".description").value(containsString("ROLE_ADMIN")))
                .andExpect(jsonPath(search + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(search + ".security[0].csrfToken").doesNotExist())
                .andExpect(jsonPath(search + ".parameters[*].name")
                        .value(containsInAnyOrder("username", "status", "page", "size", "sort")))
                .andExpect(jsonPath(search + ".parameters[?(@.name == 'status')].schema.enum[*]")
                        .value(containsInAnyOrder("ACTIVE", "INACTIVE", "BANNED")))
                .andExpect(jsonPath("$.components.schemas.*.properties.content.items['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/UserSummaryDTO")))
                .andExpect(jsonPath(search + ".responses['400'].description").value(containsString("ILLEGAL_ENUMERATION")))
                .andExpect(jsonPath(toggle + ".parameters[0].name").value("id"))
                .andExpect(jsonPath(toggle + ".description").value(containsString("ROLE_ADMIN")))
                .andExpect(jsonPath(toggle + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(toggle + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(toggle + ".responses['200'].content").doesNotExist())
                .andExpect(jsonPath(toggle + ".responses['404'].description").value(containsString("USER_NOT_FOUND")))
                .andExpect(jsonPath(toggle + ".responses['409'].description").value(containsString("OPTIMISTIC_LOCK")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @Import({UserAdminController.class, OpenApiConfiguration.class, UserAdminOpenApiConfiguration.class})
    static class TestApplication {
    }
}
