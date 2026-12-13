package com.tomas.redditclone.communities;

import com.tomas.redditclone.users.AccountPrincipal;
import com.tomas.redditclone.users.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.Locale;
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
class CommunityApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    ObjectMapper objectMapper;

    @BeforeEach
    void isolateCommunitiesInRolledBackTransaction() {
        jdbcTemplate.update("DELETE FROM posts");
        jdbcTemplate.update("DELETE FROM communities");
    }

    @Test
    void returnsEmptyPublicListWhenNoCommunitiesExist() throws Exception {
        mockMvc.perform(get("/api/communities"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void createsCommunityAndExposesItThroughPublicCaseInsensitiveLookup() throws Exception {
        var creator = account();
        String name = uniqueName();
        String canonicalName = name.toLowerCase(Locale.ROOT);
        String description = "A place to learn.\nQuestions welcome.";
        var result = mockMvc.perform(createAs(creator).content(json(name, "  Learning together  ", description)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/communities/" + canonicalName))
                .andExpect(jsonPath("$.name").value(canonicalName))
                .andExpect(jsonPath("$.title").value("Learning together"))
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(creator.profile().id(), jdbcTemplate.queryForObject(
                "SELECT created_by FROM communities WHERE id = ?", Long.class, id));

        mockMvc.perform(get("/api/communities/{name}", name.toUpperCase(Locale.ROOT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value(canonicalName))
                .andExpect(jsonPath("$.description").value(description));
    }

    @Test
    void listsCommunitiesAlphabeticallyIgnoringCase() throws Exception {
        long creatorId = account().profile().id();
        insert("Zebra", creatorId);
        insert("alpha", creatorId);
        insert("Beta", creatorId);
        mockMvc.perform(get("/api/communities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("alpha"))
                .andExpect(jsonPath("$[1].name").value("Beta"))
                .andExpect(jsonPath("$[2].name").value("Zebra"));
    }

    @Test
    void limitsDirectoryTo50Communities() throws Exception {
        long creatorId = account().profile().id();
        for (int index = 0; index < 51; index++) insert(String.format(Locale.ROOT, "comm_%02d", index), creatorId);
        mockMvc.perform(get("/api/communities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(50))
                .andExpect(jsonPath("$[0].name").value("comm_00"))
                .andExpect(jsonPath("$[49].name").value("comm_49"));
    }

    @Test
    void missingCommunityReturns404() throws Exception {
        mockMvc.perform(get("/api/communities/missing_community"))
                .andExpect(status().isNotFound()).andExpect(content().string(""));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsDuplicateNameWithoutChangingExistingCommunity(boolean differentCase) throws Exception {
        var creator = account();
        String name = uniqueName();
        mockMvc.perform(createAs(creator).content(json(name, "Original title", "Original description")))
                .andExpect(status().isCreated());
        String duplicate = differentCase ? name.toUpperCase(Locale.ROOT) : name;
        mockMvc.perform(createAs(creator).content(json(duplicate, "Other title", "Other description")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("That community name is already taken."));
        assertEquals(1, count());
        assertEquals("Original title", jdbcTemplate.queryForObject(
                "SELECT title FROM communities WHERE lower(name) = lower(?)", String.class, name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\"example\",\"title\":\"Example\"}",
            "{\"name\":\"example\",\"title\":\"Example\",\"description\":null}",
            "{\"name\":\"example\",\"title\":\"Example\",\"description\":\"\"}"})
    void descriptionCanBeOmittedNullOrEmpty(String json) throws Exception {
        mockMvc.perform(createAs(account()).content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(""));
    }

    @ParameterizedTest
    @MethodSource("invalidCommunities")
    void invalidFieldsReturn400WithoutCreatingCommunity(String json) throws Exception {
        mockMvc.perform(createAs(account()).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isMap());
        assertEquals(0, count());
    }

    static Stream<String> invalidCommunities() {
        return Stream.of(
                "{}",
                "{\"name\":null,\"title\":\"Example\"}",
                "{\"name\":\"\",\"title\":\"Example\"}",
                "{\"name\":\"ab\",\"title\":\"Example\"}",
                "{\"name\":\"abcdefghijklmnopqrstuv\",\"title\":\"Example\"}",
                "{\"name\":\"has-hyphen\",\"title\":\"Example\"}",
                "{\"name\":\"has space\",\"title\":\"Example\"}",
                "{\"name\":\"café\",\"title\":\"Example\"}",
                "{\"name\":\"example\",\"title\":null}",
                "{\"name\":\"example\",\"title\":\"    \"}",
                "{\"name\":\"example\",\"title\":\"" + "t".repeat(101) + "\"}",
                "{\"name\":\"example\",\"title\":\"Example\",\"description\":\"" + "d".repeat(501) + "\"}"
        );
    }

    @Test
    void acceptsMaximumFieldLengths() throws Exception {
        mockMvc.perform(createAs(account()).content(json("n".repeat(21), "t".repeat(100), "d".repeat(500))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("n".repeat(21)))
                .andExpect(jsonPath("$.title").value("t".repeat(100)))
                .andExpect(jsonPath("$.description").value("d".repeat(500)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "[]", "{\"name\":{},\"title\":\"Example\"}"})
    void rejectsMalformedJson(String json) throws Exception {
        mockMvc.perform(createAs(account()).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Provide a valid community JSON object."));
        assertEquals(0, count());
    }

    @Test
    void anonymousCreationRequiresLogin() throws Exception {
        mockMvc.perform(post("/api/communities").with(csrf()).contentType("application/json")
                        .content(json("example", "Example", "")))
                .andExpect(status().isUnauthorized());
        assertEquals(0, count());
    }

    @Test
    void missingCsrfIsRejected() throws Exception {
        mockMvc.perform(post("/api/communities").with(user(account())).contentType("application/json")
                        .content(json("example", "Example", "")))
                .andExpect(status().isForbidden());
        assertEquals(0, count());
    }

    @Test
    void invalidCsrfIsRejected() throws Exception {
        mockMvc.perform(post("/api/communities").with(user(account())).with(csrf().useInvalidToken())
                        .contentType("application/json").content(json("example", "Example", "")))
                .andExpect(status().isForbidden());
        assertEquals(0, count());
    }

    @Test
    void creatorComesFromSessionInsteadOfRequest() throws Exception {
        var actualCreator = account();
        var otherUser = account();
        var result = mockMvc.perform(createAs(actualCreator).content(objectMapper.writeValueAsString(Map.of(
                        "name", "example", "title", "Example", "createdBy", otherUser.profile().id(),
                        "created_by", otherUser.profile().id()))))
                .andExpect(status().isCreated()).andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(actualCreator.profile().id(), jdbcTemplate.queryForObject(
                "SELECT created_by FROM communities WHERE id = ?", Long.class, id));
    }

    private MockHttpServletRequestBuilder createAs(AccountPrincipal creator) {
        return post("/api/communities").with(user(creator)).with(csrf()).contentType("application/json");
    }

    private String json(String name, String title, String description) {
        return objectMapper.writeValueAsString(Map.of("name", name, "title", title, "description", description));
    }

    private void insert(String name, long creatorId) {
        jdbcTemplate.update("INSERT INTO communities (name, title, created_by) VALUES (?, ?, ?)", name, name, creatorId);
    }

    private AccountPrincipal account() {
        return jdbcTemplate.queryForObject("""
                INSERT INTO users (username, password_hash) VALUES (?, ?)
                RETURNING id, username, created_at
                """, (row, rowNumber) -> new AccountPrincipal(
                new UserResponse(row.getLong("id"), row.getString("username"),
                        row.getObject("created_at", OffsetDateTime.class)), "test-only-hash-placeholder"),
                uniqueName(), "test-only-hash-placeholder");
    }

    private long count() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM communities", Long.class);
    }

    private String uniqueName() {
        return "Comm_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
