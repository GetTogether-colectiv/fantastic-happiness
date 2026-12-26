package com.gettogether.posts;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PostPhotoUploadTests {

    private static final long AUTHOR_ID = 1L;
    // posts.event_id has no foreign key, so the post needs no real event.
    private static final long EVENT_ID = 999_999L;

    @TempDir
    private static Path uploadsDir;

    @DynamicPropertySource
    static void useTemporaryUploads(DynamicPropertyRegistry registry) {
        registry.add("app.uploads.dir", uploadsDir::toString);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private Long postId;

    @BeforeEach
    void createPost() {
        postId = jdbc.queryForObject("""
                INSERT INTO posts (user_id, event_id, rating)
                VALUES (?, ?, 5)
                RETURNING id
                """, Long.class, AUTHOR_ID, EVENT_ID);
    }

    @AfterEach
    void removeTestData() {
        jdbc.update("DELETE FROM posts WHERE id = ?", postId);
    }

    @Test
    void servesSeededPhotosWithoutLocalUploadsOrAuthentication() throws Exception {
        List<String> names = jdbc.queryForList(
                "SELECT DISTINCT file_name FROM post_photos WHERE file_name LIKE 'demo-photo-%'", String.class);
        assertThat(names).isNotEmpty();
        for (String name : names) {
            byte[] image = mockMvc.perform(get("/photos/{name}", name))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/jpeg"))
                    .andReturn().getResponse().getContentAsByteArray();
            assertThat(ImageIO.read(new ByteArrayInputStream(image))).as(name).isNotNull();
        }
    }

    @Test
    void servesUploadedPostPhotoAtReturnedUrl() throws Exception {
        byte[] bytes = {1, 2, 3};
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", bytes);
        String body = mockMvc.perform(multipart("/posts/{postId}/photos", postId)
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(AUTHOR_ID)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$[0]");
        mockMvc.perform(get(url).contextPath("/api"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(bytes));
    }

    @Test
    void prefersLocalFileOverBundledPhoto() throws Exception {
        String name = "demo-photo-israwmx-17415163.jpg";
        byte[] bytes = {4, 5, 6};
        Path local = Files.write(uploadsDir.resolve(name), bytes);
        try {
            mockMvc.perform(get("/photos/{name}", name))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(bytes));
        } finally {
            Files.delete(local);
        }
    }

    @Test
    void rejectsInvalidNamesAndDoesNotExposeOtherResources() throws Exception {
        mockMvc.perform(get("/photos/demo-photo-..jpg")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/photos/demo-photo-missing.jpg")).andExpect(status().isNotFound());
        mockMvc.perform(get("/photos/application.yml")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsFileWithoutContentTypeWithReadableMessage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", null, new byte[] {1, 2, 3});

        mockMvc.perform(multipart("/posts/{postId}/photos", postId)
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(AUTHOR_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only JPG, PNG or WebP up to 5 MB"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM post_photos WHERE post_id = ?", Integer.class, postId))
                .isZero();
    }
}
