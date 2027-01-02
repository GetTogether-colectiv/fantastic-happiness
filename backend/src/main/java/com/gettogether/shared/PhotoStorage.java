package com.gettogether.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Validates, stores and serves uploaded photos, for every module that accepts them. */
@Component
public class PhotoStorage {

    private static final Logger log = LoggerFactory.getLogger(PhotoStorage.class);
    private static final Map<String, String> EXTENSIONS_BY_CONTENT_TYPE = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");
    private static final String INVALID_FILE_NAME_MESSAGE = "Invalid file name";

    private final Path uploadsDir;
    private final DataSize maxFileSize;
    private final String invalidPhotoMessage;
    private final String photosBaseUrl;

    PhotoStorage(@Value("${app.uploads.dir}") Path uploadsDir,
            @Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize,
            @Value("${server.servlet.context-path}") String contextPath) {
        this.uploadsDir = uploadsDir.toAbsolutePath().normalize();
        this.maxFileSize = maxFileSize;
        this.invalidPhotoMessage = "Only JPG, PNG or WebP up to " + maxFileSize.toMegabytes() + " MB";
        // Relative URL, so the browser loads photos through the same host (and Angular proxy) as the API.
        this.photosBaseUrl = contextPath + PhotoController.PHOTOS_PATH + "/";
    }

    /** Throws a {@link BadRequestException} with a readable message when the file can't be used as a photo. */
    public void validate(MultipartFile file) {
        String contentType = file.getContentType();
        boolean allowedType = contentType != null && EXTENSIONS_BY_CONTENT_TYPE.containsKey(contentType);
        if (file.isEmpty() || !allowedType || file.getSize() > maxFileSize.toBytes()) {
            throw new BadRequestException(invalidPhotoMessage);
        }
    }

    /** Validates and saves the photo, returning its new file name. */
    public String store(MultipartFile file) {
        validate(file);
        String fileName = UUID.randomUUID() + "." + EXTENSIONS_BY_CONTENT_TYPE.get(file.getContentType());
        try (InputStream content = file.getInputStream()) {
            Files.createDirectories(uploadsDir);
            Files.copy(content, uploadsDir.resolve(fileName));
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not store photo " + fileName, exception);
        }
        return fileName;
    }

    public String urlOf(String fileName) {
        return photosBaseUrl + fileName;
    }

    /**
     * Deletes the uploaded file behind the URL. Does nothing for null and for images hosted elsewhere. A file that
     * can't be deleted is only logged, because the change that made it unused is already saved.
     */
    public void deleteByUrl(String url) {
        if (url == null || !url.startsWith(photosBaseUrl)) {
            return;
        }
        String fileName = url.substring(photosBaseUrl.length());
        if (!isPlainFileName(fileName)) {
            return;
        }
        try {
            Files.deleteIfExists(uploadsDir.resolve(fileName));
        } catch (IOException exception) {
            log.warn("Could not delete photo {}", fileName, exception);
        }
    }

    /** The uploaded photo behind the URL; empty for no photo, images hosted elsewhere and missing files. */
    public Optional<Resource> findByUrl(String url) {
        if (url == null || !url.startsWith(photosBaseUrl)) {
            return Optional.empty();
        }
        String fileName = url.substring(photosBaseUrl.length());
        if (!isPlainFileName(fileName)) {
            return Optional.empty();
        }
        try {
            return Optional.of(load(fileName));
        } catch (NotFoundException exception) {
            return Optional.empty();
        }
    }

    Resource load(String fileName) {
        if (!isPlainFileName(fileName)) {
            throw new BadRequestException(INVALID_FILE_NAME_MESSAGE);
        }
        Resource photo = new FileSystemResource(uploadsDir.resolve(fileName));
        if (photo.isReadable()) {
            return photo;
        }
        if (fileName.startsWith("demo-photo-") && fileName.endsWith(".jpg")) {
            Resource demo = new ClassPathResource("demo-photos/" + fileName);
            if (demo.isReadable()) {
                return demo;
            }
        }
        throw new NotFoundException("Photo " + fileName + " not found");
    }

    private static boolean isPlainFileName(String fileName) {
        return !fileName.isBlank() && !fileName.contains("..") && !fileName.contains("/") && !fileName.contains("\\");
    }
}
