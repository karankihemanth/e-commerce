package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.util.FileValidator;
import com.banglestore.banglestorebackend.util.InputValidator;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class FileStorageService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final Path imageStorageRoot;
    private final FileValidator fileValidator;

    public FileStorageService(Path imageStorageRoot, FileValidator fileValidator) {
        this.imageStorageRoot = imageStorageRoot;
        this.fileValidator = fileValidator;
    }

    /**
     * Validates all images before writing any to disk; cleans up partial writes on failure.
     * Single file: image_name_timestamp.ext
     * Multiple files: image_name_1_timestamp.ext, image_name_2_timestamp.ext, ...
     */
    public List<String> storeImages(List<MultipartFile> files) {
        fileValidator.validateBatchCount(files);

        List<FileValidator.ValidatedImage> validated = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            validated.add(fileValidator.validateImage(file));
        }

        String timestamp = LocalDateTime.now().format(TS_FMT);
        boolean multiple = validated.size() > 1;
        List<String> savedFilenames = new ArrayList<>(validated.size());

        try {
            for (int i = 0; i < validated.size(); i++) {
                FileValidator.ValidatedImage img = validated.get(i);
                String candidate = multiple
                        ? img.safeBaseName() + "_" + (i + 1) + "_" + timestamp + "." + img.extension()
                        : img.safeBaseName() + "_" + timestamp + "." + img.extension();

                Path target = resolveSafePath(candidate);
                // Ensure zero filename collisions even under same-millisecond requests.
                int collision = 1;
                while (Files.exists(target)) {
                    candidate = img.safeBaseName() + "_" + (i + 1) + "_" + collision + "_" + timestamp + "." + img.extension();
                    target = resolveSafePath(candidate);
                    collision++;
                }

                Files.write(target, img.bytes(), StandardOpenOption.CREATE_NEW);
                savedFilenames.add(candidate);
            }
            return savedFilenames;
        } catch (IOException ex) {
            for (String filename : savedFilenames) {
                deleteQuietly(filename);
            }
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to save uploaded images.");
        }
    }

    public Resource loadImage(String filename) {
        if (!InputValidator.isValidImageFilename(filename)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid image filename.");
        }
        Path target = resolveSafePath(filename);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Image not found.");
        }
        try {
            return new UrlResource(target.toUri());
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read image.");
        }
    }

    public MediaType resolveMediaType(String filename) {
        return filename != null && filename.endsWith(".png")
                ? MediaType.IMAGE_PNG
                : MediaType.IMAGE_JPEG;
    }

    public void deleteQuietly(String filename) {
        if (!InputValidator.isValidImageFilename(filename)) {
            return;
        }
        try {
            Files.deleteIfExists(resolveSafePath(filename));
        } catch (IOException ignored) {
        }
    }

    private Path resolveSafePath(String filename) {
        Path resolved = imageStorageRoot.resolve(filename).normalize();
        if (!resolved.startsWith(imageStorageRoot)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid storage path.");
        }
        return resolved;
    }
}
