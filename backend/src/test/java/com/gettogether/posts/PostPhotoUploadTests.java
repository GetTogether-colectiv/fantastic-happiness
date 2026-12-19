package com.gettogether.posts;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PostPhotoUploadTests {

    private static final long AUTHOR_ID = 1L;
    // posts.event_id has no foreign key, so the post needs no real event.
    private static final long EVENT_ID = 999_999L;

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
