package com.biofusion.enrollment.application;

import com.biofusion.shared.ApiException;
import java.io.*;
import java.util.Set;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;

final class ImageCheck {
    /** Checks real content, not the file name. Returns the content type. */
    static String check(byte[] bytes, Set<String> allowed) {
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                reader.setInput(in);
                var format = reader.getFormatName().toLowerCase().replace("tiff", "tif");
                if (!allowed.contains(format) || reader.getWidth(0) > 4096 || reader.getHeight(0) > 4096) {
                    throw invalid();
                }
                reader.read(0);   // fails on corrupt data
                return "image/" + format;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "INVALID_IMAGE", "Unsupported or invalid image");
    }
}