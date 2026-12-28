package com.biofusion.storage;

import java.io.*;
import java.nio.file.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SampleStore {
    private final Path root;
    private final Encryption encryption;

    public SampleStore(@Value("${biofusion.sample-dir}") Path root, Encryption encryption) {
        this.root = root;
        this.encryption = encryption;
    }

    /** File layout: 12-byte nonce followed by ciphertext. */
    public void save(String name, byte[] plain, String context) {
        var sealed = encryption.encrypt(plain, context);
        try {
            Files.createDirectories(root);
            try (var out = Files.newOutputStream(root.resolve(name), StandardOpenOption.CREATE_NEW)) {
                out.write(sealed.nonce());
                out.write(sealed.ciphertext());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void delete(String name) {
        try {
            Files.deleteIfExists(root.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}