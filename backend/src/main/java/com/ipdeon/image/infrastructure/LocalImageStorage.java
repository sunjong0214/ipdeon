package com.ipdeon.image.infrastructure;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.ipdeon.image.application.ImageStorage;
import com.ipdeon.image.application.ImageValidator;

@Component
public class LocalImageStorage implements ImageStorage {
    private static final Pattern KEY = Pattern.compile("[0-9a-f]{32}\\.(jpg|png|webp)");
    private final Path directory;

    public LocalImageStorage(@Value("${ipdeon.images.directory}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    private Path path(String key) throws IOException {
        if (!KEY.matcher(key).matches()) throw new IOException("Invalid image key");
        return directory.resolve(key);
    }

    @Override
    public void save(String key, byte[] content) throws IOException {
        var target = path(key);
        Files.createDirectories(directory);
        Files.write(target, content, StandardOpenOption.CREATE_NEW);
    }

    @Override
    public byte[] read(String key) throws IOException {
        try (var input = Files.newInputStream(path(key), LinkOption.NOFOLLOW_LINKS)) {
            byte[] content = input.readNBytes(ImageValidator.MAX_BYTES + 1);
            if (content.length > ImageValidator.MAX_BYTES) throw new IOException("Unexpected image size");
            return content;
        }
    }

    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(path(key));
    }
}
