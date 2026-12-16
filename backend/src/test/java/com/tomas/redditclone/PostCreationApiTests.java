package com.tomas.redditclone;

import com.tomas.redditclone.users.AccountPrincipal;
import com.tomas.redditclone.users.RegistrationRequest;
import com.tomas.redditclone.users.RegistrationService;
import com.tomas.redditclone.users.UserResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PostCreationApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    RegistrationService registrationService;

    private long communityId;

    @BeforeEach
    void createCommunityForPublishing() {
        var creator = account();
        communityId = jdbcTemplate.queryForObject(
                "INSERT INTO communities (name, title, created_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, uniqueUsername(), "Test community", creator.profile().id());
    }

    @Test
    void createsPostOwnedBySignedInUserAndReturnsLocation() throws Exception {
        var author = account();
        String body = "First line\n\n  Indented second paragraph.  ";
        var result = mockMvc.perform(postAs(author).content(json("  My first post  ", body)))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.title").value("My first post"))
                .andExpect(jsonPath("$.body").value(body))
                .andExpect(jsonPath("$.community.id").value(communityId))
                .andExpect(jsonPath("$.community.name").isString())
                .andExpect(jsonPath("$.author.id").value(author.profile().id()))
                .andExpect(jsonPath("$.author.username").value(author.profile().username()))
                .andExpect(jsonPath("$.author.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.createdAt").isString())
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertEquals("/api/posts/" + id, result.getResponse().getHeader("Location"));
        assertEquals(author.profile().id(), jdbcTemplate.queryForObject(
                "SELECT author_id FROM posts WHERE id = ?", Long.class, id));
        mockMvc.perform(get("/api/posts/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("My first post"))
                .andExpect(jsonPath("$.body").value(body));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"title\":\"Title only\"}", "{\"title\":\"Null body\",\"body\":null}", "{\"title\":\"Empty body\",\"body\":\"\"}"})
    void acceptsMissingNullOrEmptyBody(String json) throws Exception {
        mockMvc.perform(postAs(account()).content(withCommunity(json)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value(""));
    }

    @Test
    void acceptsTitleAndBodyAtMaximumLengths() throws Exception {
        mockMvc.perform(postAs(account()).content(json("t".repeat(300), "b".repeat(40_000))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("t".repeat(300)))
                .andExpect(jsonPath("$.body").value("b".repeat(40_000)));
    }

    @ParameterizedTest
    @MethodSource("invalidPosts")
    void rejectsInvalidContentWithoutSavingPost(String json) throws Exception {
        long before = postCount();
        mockMvc.perform(postAs(account()).content(withCommunity(json)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.errors").isMap());
        assertEquals(before, postCount());
    }

    static Stream<String> invalidPosts() {
        return Stream.of(
                "{}",
                "{\"title\":null}",
                "{\"title\":\"\"}",
                "{\"title\":\"    \"}",
                "{\"title\":\"" + "t".repeat(301) + "\"}",
                "{\"title\":\"Too much body\",\"body\":\"" + "b".repeat(40_001) + "\"}"
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "[]", "{\"title\":{},\"body\":\"text\"}"})
    void rejectsMalformedJson(String json) throws Exception {
        long before = postCount();
        mockMvc.perform(postAs(account()).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Provide a valid post JSON object."));
        assertEquals(before, postCount());
    }

    @Test
    void rejectsAnonymousCreationEvenWithCsrf() throws Exception {
        long before = postCount();
        mockMvc.perform(post("/api/posts").with(csrf()).contentType("application/json")
                        .content(json("Anonymous post", "")))
                .andExpect(status().isUnauthorized());
        assertEquals(before, postCount());
    }

    @Test
    void rejectsMissingCsrfEvenWhenSignedIn() throws Exception {
        long before = postCount();
        mockMvc.perform(post("/api/posts").with(user(account())).contentType("application/json")
                        .content(json("No CSRF", "")))
                .andExpect(status().isForbidden());
        assertEquals(before, postCount());
    }

    @Test
    void rejectsInvalidCsrf() throws Exception {
        long before = postCount();
        mockMvc.perform(post("/api/posts").with(user(account())).with(csrf().useInvalidToken())
                        .contentType("application/json").content(json("Bad CSRF", "")))
                .andExpect(status().isForbidden());
        assertEquals(before, postCount());
    }

    @Test
    void cannotAssignPostToAnotherUserThroughRequestFields() throws Exception {
        var actualAuthor = account();
        var otherUser = account();
        String payload = objectMapper.writeValueAsString(Map.of(
                "title", "My own post", "body", "Not someone else's post.",
                "authorId", otherUser.profile().id(), "author_id", otherUser.profile().id()));
        var result = mockMvc.perform(postAs(actualAuthor).content(withCommunity(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.id").value(actualAuthor.profile().id()))
                .andExpect(jsonPath("$.author.username").value(actualAuthor.profile().username()))
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(actualAuthor.profile().id(), jdbcTemplate.queryForObject(
                "SELECT author_id FROM posts WHERE id = ?", Long.class, id));
    }

    @Test
    void createsPostUsingRealLoginSessionAndFreshCsrfToken() throws Exception {
        var profile = registrationService.register(new RegistrationRequest(uniqueUsername(), "post-test-passphrase"));
        var csrfResult = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) csrfResult.getRequest().getSession(false);
        var csrfToken = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
        mockMvc.perform(post("/api/auth/login").session(session)
                        .header(csrfToken.get("headerName").asString(), csrfToken.get("token").asString())
                        .param("username", profile.username()).param("password", "post-test-passphrase"))
                .andExpect(status().isOk());

        var freshCsrfResult = mockMvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        var freshToken = objectMapper.readTree(freshCsrfResult.getResponse().getContentAsString());
        var result = mockMvc.perform(post("/api/posts").session(session)
                        .header(freshToken.get("headerName").asString(), freshToken.get("token").asString())
                        .contentType("application/json").content(json("From a real session", "Hello!")))
                .andExpect(status().isCreated()).andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(profile.id(), jdbcTemplate.queryForObject(
                "SELECT author_id FROM posts WHERE id = ?", Long.class, id));
    }

    private MockHttpServletRequestBuilder postAs(AccountPrincipal author) {
        return post("/api/posts").with(user(author)).with(csrf()).contentType("application/json");
    }

    private AccountPrincipal account() {
        return jdbcTemplate.queryForObject("""
                INSERT INTO users (username, password_hash) VALUES (?, ?)
                RETURNING id, username, created_at
                """, (row, rowNumber) -> new AccountPrincipal(
                new UserResponse(row.getLong("id"), row.getString("username"),
                        row.getObject("created_at", OffsetDateTime.class)), "test-only-hash-placeholder"),
                uniqueUsername(), "test-only-hash-placeholder");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"communityId\":null}", "{\"communityId\":0}", "{\"communityId\":-1}"})
    void requiresPositiveCommunityId(String raw) throws Exception {
        var data = (ObjectNode) objectMapper.readTree(raw);
        data.put("title", "A valid title");
        long before = postCount();
        mockMvc.perform(postAs(account()).content(objectMapper.writeValueAsString(data)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.communityId").isString());
        assertEquals(before, postCount());
    }

    @Test
    void rejectsNonexistentCommunityWithoutSavingPost() throws Exception {
        long before = postCount();
        String payload = objectMapper.writeValueAsString(Map.of("title", "Valid title", "communityId", Long.MAX_VALUE));
        mockMvc.perform(postAs(account()).content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.communityId").value("Choose an existing community."));
        assertEquals(before, postCount());
    }

    private String withCommunity(String json) {
        var data = (ObjectNode) objectMapper.readTree(json);
        data.put("communityId", communityId);
        return objectMapper.writeValueAsString(data);
    }

    private String json(String title, String body) {
        return objectMapper.writeValueAsString(Map.of("title", title, "body", body, "communityId", communityId));
    }

    private long postCount() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM posts", Long.class);
    }

    private String uniqueUsername() {
        return "User_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
