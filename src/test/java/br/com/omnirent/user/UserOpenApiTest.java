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
import br.com.omnirent.config.openapi.UserOpenApiConfiguration;

@SpringBootTest(classes = UserOpenApiTest.TestApplication.class,
        properties = "spring.config.location=optional:classpath:/openapi-contract-test.properties")
@AutoConfigureMockMvc(addFilters = false)
class UserOpenApiTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService userService;

    @Test
    void documentsSignedInProfileAndStatusOptions() throws Exception {
        String profile = "$.paths['/user/find'].get";
        String session = "$.paths['/user/me'].get";
        String enums = "$.paths['/user/enums'].get";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths.length()").value(6))
                .andExpect(jsonPath("$.paths['/admin/users']").doesNotExist())
                .andExpect(jsonPath(profile + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(profile + ".security[0].csrfToken").doesNotExist())
                .andExpect(jsonPath(profile + ".responses['200'].content.*.schema['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/UserDetailsDTO")))
                .andExpect(jsonPath(session + ".responses['200'].content.*.schema['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/LoggedUserResponseDTO")))
                .andExpect(jsonPath(session + ".responses['404'].description").value(containsString("USER_NOT_FOUND")))
                .andExpect(jsonPath(enums + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(enums + ".parameters[0].schema.enum[*]").value(containsInAnyOrder("en-US", "pt-BR")));
    }

    @Test
    void documentsProfileStatusAndPreferenceWrites() throws Exception {
        String update = "$.paths['/user/update'].put";
        String changeStatus = "$.paths['/user/changeStatus'].patch";
        String preferences = "$.paths['/user/changePreferences'].patch";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(update + ".security[0].accessToken").isArray())
                .andExpect(jsonPath(update + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(update + ".requestBody.content['application/json'].example.birthDate").value("1990-01-01"))
                .andExpect(jsonPath(update + ".responses['409'].content['application/json'].schema.anyOf[*]['$ref']")
                        .value(containsInAnyOrder("#/components/schemas/ApiErrorResponse",
                                "#/components/schemas/ValidationErrorResponse")))
                .andExpect(jsonPath(changeStatus + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(changeStatus + ".responses['200'].content").doesNotExist())
                .andExpect(jsonPath(changeStatus + ".responses['200'].headers['Set-Cookie']").exists())
                .andExpect(jsonPath(changeStatus + ".responses['403'].description").value(containsString("USER_BANNED")))
                .andExpect(jsonPath(preferences + ".security[0].csrfToken").isArray())
                .andExpect(jsonPath(preferences + ".requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/UserPreferencesDTO"))
                .andExpect(jsonPath(preferences + ".responses['409'].description").value(containsString("OPTIMISTIC_LOCK")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @Import({UserController.class, UserAdminController.class, OpenApiConfiguration.class, UserOpenApiConfiguration.class})
    static class TestApplication {
    }
}
