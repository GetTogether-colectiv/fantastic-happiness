package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EventCoverTests {

    private static final long ORGANIZER = 1L;
    private static final long OTHER_USER = 2L;
    private static final long UNKNOWN_EVENT_ID = 999_999L;
    private static final byte[] PHOTO = {1, 2, 3};
    private static final int TOO_MANY_BYTES = 5 * 1024 * 1024 + 1;
    private static final String EXTERNAL_URL = "https://example.com/cover.jpg";
    private static final String INVALID_PHOTO_MESSAGE = "Only JPG, PNG or WebP up to 5 MB";

    @TempDir
    private static Path uploadsDir;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private Long eventId;

    @DynamicPropertySource
    static void useTemporaryUploads(DynamicPropertyRegistry registry) {
        registry.add("app.uploads.dir", uploadsDir::toString);
    }

    @BeforeEach
    void createEvent() {
        eventId = jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, image_url, organizer_id)
                VALUES ('Cover test', 'TECH', '2998-06-01T10:00:00Z', '2998-06-01T12:00:00Z', 'Cluj-Napoca',
                        'Test location', ?, ?)
                RETURNING id
                """, Long.class, EXTERNAL_URL, ORGANIZER);
    }

    @AfterEach
    void removeTestData() throws IOException {
        jdbc.update("DELETE FROM events WHERE id = ?", eventId);
        for (Path file : uploadedFiles()) {
            Files.delete(file);
        }
    }

    @ParameterizedTest
    @CsvSource({"image/jpeg, jpg", "image/png, png", "image/webp, webp"})
    void showsTheUploadedCoverOnTheEvent(String contentType, String extension) throws Exception {
        String url = uploadedUrl(upload(ORGANIZER, eventId, photo(contentType)));

        assertThat(url).startsWith("/api/photos/").endsWith("." + extension);
        mockMvc.perform(get("/events/{id}", eventId).header(HttpHeaders.AUTHORIZATION, tokens.bearer(OTHER_USER)))
                .andExpect(jsonPath("$.imageUrl").value(url));
        mockMvc.perform(get(url.substring("/api".length())))
                .andExpect(status().isOk())
                .andExpect(content().contentType(contentType))
                .andExpect(content().bytes(PHOTO));
    }

    @Test
    void deletesTheOldFileWhenTheCoverIsReplaced() throws Exception {
        upload(ORGANIZER, eventId, photo("image/jpeg")).andExpect(status().isOk());

        String newUrl = uploadedUrl(upload(ORGANIZER, eventId, photo("image/png")));

        assertThat(uploadedFiles()).singleElement()
                .satisfies(file -> assertThat(newUrl).endsWith("/" + file.getFileName()));
    }

    @Test
    void removesTheCoverAndItsFile() throws Exception {
        upload(ORGANIZER, eventId, photo("image/jpeg")).andExpect(status().isOk());

        remove(ORGANIZER).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(nullValue()));

        assertThat(uploadedFiles()).isEmpty();
    }

    @Test
    void removesACoverHostedElsewhere() throws Exception {
        remove(ORGANIZER).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(nullValue()));
    }

    @Test
    void letsOnlyTheOrganizerChangeTheCover() throws Exception {
        upload(OTHER_USER, eventId, photo("image/jpeg")).andExpect(status().isForbidden());
        remove(OTHER_USER).andExpect(status().isForbidden());

        assertThat(imageUrl()).isEqualTo(EXTERNAL_URL);
        assertThat(uploadedFiles()).isEmpty();
    }

    @Test
    void answersNotFoundForAnUnknownEvent() throws Exception {
        upload(ORGANIZER, UNKNOWN_EVENT_ID, photo("image/jpeg")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsFilesOfTheWrongTypeOrSize() throws Exception {
        List<MockMultipartFile> invalidFiles = List.of(
                photo("image/gif"),
                new MockMultipartFile("file", "cover.jpg", null, PHOTO),
                new MockMultipartFile("file", "cover.jpg", "image/jpeg", new byte[0]),
                new MockMultipartFile("file", "cover.jpg", "image/jpeg", new byte[TOO_MANY_BYTES]));

        for (MockMultipartFile file : invalidFiles) {
            upload(ORGANIZER, eventId, file)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(INVALID_PHOTO_MESSAGE));
        }

        assertThat(imageUrl()).isEqualTo(EXTERNAL_URL);
        assertThat(uploadedFiles()).isEmpty();
    }

    @Test
    void keepsTheCoverWhenTheEventIsEdited() throws Exception {
        mockMvc.perform(put("/events/{id}", eventId)
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(ORGANIZER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Cover test edited",
                                  "category": "TECH",
                                  "startsAt": "2998-06-01T10:00:00Z",
                                  "endsAt": "2998-06-01T12:00:00Z",
                                  "locationName": "Test location",
                                  "city": "Cluj-Napoca",
                                  "imageUrl": "/api/photos/someone-elses.jpg"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cover test edited"))
                .andExpect(jsonPath("$.imageUrl").value(EXTERNAL_URL));
    }

    private ResultActions upload(long userId, long id, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart(HttpMethod.PUT, "/events/{id}/cover", id)
                .file(file)
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private ResultActions remove(long userId) throws Exception {
        return mockMvc.perform(delete("/events/{id}/cover", eventId)
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private static String uploadedUrl(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.imageUrl");
    }

    private static MockMultipartFile photo(String contentType) {
        return new MockMultipartFile("file", "cover", contentType, PHOTO);
    }

    private String imageUrl() {
        return jdbc.queryForObject("SELECT image_url FROM events WHERE id = ?", String.class, eventId);
    }

    private static List<Path> uploadedFiles() throws IOException {
        try (Stream<Path> files = Files.list(uploadsDir)) {
            return files.toList();
        }
    }
}
