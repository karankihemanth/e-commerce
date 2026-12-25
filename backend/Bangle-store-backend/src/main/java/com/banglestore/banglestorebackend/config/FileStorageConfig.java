package com.banglestore.banglestorebackend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class FileStorageConfig {

    @Bean
    public Path imageStorageRoot(@Value("${app.storage.image-directory:uploads/images}") String imageDir) {
        Path root = Paths.get(imageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to initialize image storage directory", ex);
        }
        return root;
    }
}
