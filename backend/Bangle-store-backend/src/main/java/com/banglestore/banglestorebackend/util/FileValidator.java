package com.banglestore.banglestorebackend.util;

import com.banglestore.banglestorebackend.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class FileValidator {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png");
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("image/jpeg", "image/jpg", "image/png");

    private final long maxFileSizeBytes;
    private final int maxFilesPerRequest;

    public FileValidator(
            @Value("${app.storage.max-file-size-bytes:5242880}") long maxFileSizeBytes,
            @Value("${app.storage.max-files-per-request:10}") int maxFilesPerRequest
    ) {
        this.maxFileSizeBytes = maxFileSizeBytes;
        this.maxFilesPerRequest = maxFilesPerRequest;
    }

    public record ValidatedImage(String extension, String mimeType, byte[] bytes, String safeBaseName) {
    }

    public void validateBatchCount(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please attach at least one JPG, JPEG, or PNG image.");
        }
        if (files.size() > maxFilesPerRequest) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "You can upload a maximum of " + maxFilesPerRequest + " images per request."
            );
        }
    }

    public ValidatedImage validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Empty image file is not allowed.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "Each image must be 5 MB or smaller.");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank() || InputSanitizer.hasPathTraversal(originalName)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid image filename.");
        }

        // Reject double extensions like "bangle.php.jpg" or "bangle.svg.png"
        long dotCount = originalName.chars().filter(ch -> ch == '.').count();
        if (dotCount != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid image filename. Multiple extensions are not allowed.");
        }

        int dotIdx = originalName.lastIndexOf('.');
        String ext = originalName.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only JPG, JPEG, and PNG images are allowed.");
        }

        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME_TYPES.contains(contentType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only JPG, JPEG, and PNG MIME types are allowed.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unable to read uploaded image file.");
        }

        String detectedFormat = detectMagicFormat(bytes);
        if (detectedFormat == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File content is not a valid JPEG or PNG image.");
        }

        boolean extMatchesContent = ("png".equals(detectedFormat) && "png".equals(ext))
                || ("jpeg".equals(detectedFormat) && ("jpg".equals(ext) || "jpeg".equals(ext)));
        if (!extMatchesContent) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Image extension does not match actual binary image format.");
        }

        verifyDecodableImage(bytes);

        String resolvedMime = "png".equals(detectedFormat) ? "image/png" : "image/jpeg";
        return new ValidatedImage(ext, resolvedMime, bytes, InputSanitizer.sanitizeFileBaseName(originalName));
    }

    private String detectMagicFormat(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "png";
        }
        return null;
    }

    private void verifyDecodableImage(byte[] bytes) {
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes);
             ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            if (iis == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded file is not a valid image stream.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded file is not a supported JPEG or PNG image.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded file has invalid image dimensions.");
                }
                if (width > 10_000 || height > 10_000 || ((long) width * (long) height) > 40_000_000L) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Image dimensions exceed safe limits.");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded file is not a valid decodable image.");
                }
            } finally {
                reader.dispose();
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded image could not be decoded.");
        }
    }
}
