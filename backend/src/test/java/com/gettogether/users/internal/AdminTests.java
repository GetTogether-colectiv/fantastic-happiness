package com.gettogether.users.internal;

import com.gettogether.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.admin.email=" + AdminTests.ADMIN_EMAIL,
        "app.admin.password=" + AdminTests.PASSWORD})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminTests {

    static final String ADMIN_EMAIL = "admin@gettogether.test";
    static final String PASSWORD = "TestAdmin1!";
    private static final String USER_EMAIL = "plain.user@gettogether.test";
    private static final String ADMIN_PATH = "/admin/anything";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdminSeeder seeder;

    @Value("${server.servlet.context-path}")
    private String contextPath;

    @AfterEach
    void restore() {
        jdbc.update("DELETE FROM users WHERE email = ?", USER_EMAIL);
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", ADMIN_EMAIL);
    }

    @Test
    void createsTheConfiguredAdminAtStartupOnlyOnce() {
        seeder.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForList("SELECT role FROM users WHERE email = ?", String.class, ADMIN_EMAIL))
                .containsExactly("ADMIN");
    }

    @Test
    void seededAndRegisteredUsersAreNormalUsersEvenWhenTheyAskToBeAdmin() throws Exception {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN'", Integer.class)).isOne();

        register().andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    void adminPathsAreForAdminsOnly() throws Exception {
        String userToken = token(register());
        String adminToken = token(login(ADMIN_EMAIL));

        call(null).andExpect(status().isUnauthorized());
        call(userToken).andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        // Nothing is mapped there, so getting as far as "not found" means the admin was let through.
        call(adminToken).andExpect(status().isNotFound());
    }

    @Test
    void takingTheRoleAwayAppliesToTokensAlreadyIssued() throws Exception {
        String adminToken = token(login(ADMIN_EMAIL));
        jdbc.update("UPDATE users SET role = 'USER' WHERE email = ?", ADMIN_EMAIL);

        call(adminToken).andExpect(status().isForbidden());
    }

    @Test
    void neverPromotesAnAccountThatSomeoneRegistered() {
        jdbc.update("UPDATE users SET role = 'USER' WHERE email = ?", ADMIN_EMAIL);

        seeder.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE email = ?", String.class, ADMIN_EMAIL))
                .isEqualTo("USER");
    }

    private ResultActions register() throws Exception {
        return send("/auth/register",
                Map.of("name", "Plain User", "email", USER_EMAIL, "password", PASSWORD, "role", "ADMIN"));
    }

    private ResultActions login(String email) throws Exception {
        return send("/auth/login", Map.of("email", email, "password", PASSWORD));
    }

    private ResultActions send(String path, Map<String, String> body) throws Exception {
        return mockMvc.perform(post(contextPath + path).contextPath(contextPath)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(body)));
    }

    private ResultActions call(String token) throws Exception {
        var request = get(contextPath + ADMIN_PATH).contextPath(contextPath);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private static String token(ResultActions response) throws Exception {
        return JsonPath.parse(response.andReturn().getResponse().getContentAsString()).read("$.token", String.class);
    }
}
