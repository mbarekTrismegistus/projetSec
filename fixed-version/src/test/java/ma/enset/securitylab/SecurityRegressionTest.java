package ma.enset.securitylab;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:securitylab;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class SecurityRegressionTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String token(String username, String password) throws Exception {
        String body = json.writeValueAsString(new AuthController.LoginRequest(username, password));
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("token").asText();
    }

    private long bobResourceId() throws Exception {
        String body = mvc.perform(get("/api/resources")
                        .header("Authorization", "Bearer " + token("bob", "bob123")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get(0).get("id").asLong();
    }

    private long createResource(String username, String password, String title, String body) throws Exception {
        String input = json.writeValueAsString(new ResourceController.ResourceInput(title, body));
        String response = mvc.perform(post("/api/resources")
                        .header("Authorization", "Bearer " + token(username, password))
                        .contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asLong();
    }

    @Test
    void ownerCanListOwnResources() throws Exception {
        mvc.perform(get("/api/resources").header("Authorization", "Bearer " + token("alice", "alice123")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quarterly planning brief")))
                .andExpect(content().string(not(containsString("Operations handover"))));
    }

    @Test
    void openApiDocumentContainsResourceEndpoints() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/resources")));
    }

    @Test
    void browserRoutesForwardToApplicationShell() throws Exception {
        for (String path : new String[] {"/documents/2", "/admin/users", "/admin/documents"}) {
            mvc.perform(get(path)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-nav=\"admin-users\"")))
                .andExpect(content().string(containsString("data-nav=\"admin-documents\"")));
    }

    @Test
    void adminCanLoadPeopleAndAllDocuments() throws Exception {
        String adminToken = token("admin", "admin123");
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"username\":\"alice\"")))
                .andExpect(content().string(containsString("\"username\":\"admin\"")));
        mvc.perform(get("/api/admin/resources").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"ownerName\":\"alice\"")))
                .andExpect(content().string(containsString("\"ownerName\":\"bob\"")));
    }

    @Test
    void userCannotLoadEitherAdminDataEndpoint() throws Exception {
        String aliceToken = token("alice", "alice123");
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/resources").header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedAdminDataRequestsAreRejected() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/resources")).andExpect(status().isUnauthorized());
    }

    @Test
    void aliceCannotReadEditDeleteOrPreviewBobsResource() throws Exception {
        long bobId = bobResourceId();
        String aliceToken = token("alice", "alice123");
        String input = json.writeValueAsString(new ResourceController.ResourceInput("Changed", "Changed"));
        mvc.perform(get("/api/resources/{id}", bobId).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/resources/{id}", bobId).header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/resources/{id}", bobId).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/resources/{id}/preview", bobId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/resources/{id}", bobId)
                        .header("Authorization", "Bearer " + token("bob", "bob123")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Operations handover")));
    }

    @Test
    void ownerAndAdminCanManageAuthorizedResource() throws Exception {
        long id = createResource("alice", "alice123", "Working note", "Initial content");
        String aliceToken = token("alice", "alice123");
        String adminToken = token("admin", "admin123");
        String input = json.writeValueAsString(new ResourceController.ResourceInput("Updated note", "Updated content"));
        mvc.perform(put("/api/resources/{id}", id).header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Updated note")));
        mvc.perform(get("/api/resources/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/resources/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/resources/{id}", id).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sqlInjectionSearchDoesNotReturnOtherOwners() throws Exception {
        String aliceToken = token("alice", "alice123");
        mvc.perform(get("/api/resources/search").param("q", "Quarterly")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quarterly planning brief")));
        mvc.perform(get("/api/resources/search").param("q", "x%' OR 1=1 -- ")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void previewEscapesStoredMarkup() throws Exception {
        String payload = "<img src=x onerror=alert(1)>";
        long id = createResource("alice", "alice123", payload, payload);
        mvc.perform(get("/api/resources/{id}/preview", id)
                        .header("Authorization", "Bearer " + token("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;img src=x onerror=alert(1)&gt;")))
                .andExpect(content().string(not(containsString(payload))));
    }

    @Test
    void fifthWrongPasswordLocksAccountForOneMinute() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ratecase\",\"password\":\"ratecase123\"}"))
                .andExpect(status().isCreated());
        String wrong = json.writeValueAsString(new AuthController.LoginRequest("ratecase", "wrongpassword"));
        for (int attempt = 0; attempt < 4; attempt++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ratecase\",\"password\":\"ratecase123\"}"))
                .andExpect(status().isTooManyRequests());
        token("admin", "admin123");
    }
}
