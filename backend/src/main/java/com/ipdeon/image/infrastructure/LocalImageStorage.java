package com.ipdeon.image.infrastructure;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.attribute.BasicFileAttributes;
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

    private Path isolated(String key) throws IOException {
        return path(key).resolveSibling(key + ".withdraw");
    }

    private void moveIfPresent(Path from, Path to) throws IOException {
        if (!Files.notExists(to, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Image target unavailable");
        try {
            var source = Files.readAttributes(from, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!source.isRegularFile()) throw new IOException("Unexpected image type");
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        } catch (NoSuchFileException missing) {
            if (!Files.notExists(from, LinkOption.NOFOLLOW_LINKS)) throw missing;
        }
    }

    @Override
    public void quarantine(String key) throws IOException {
        moveIfPresent(path(key), isolated(key));
    }

    @Override
    public void restore(String key) throws IOException {
        if (!Files.notExists(isolated(key), LinkOption.NOFOLLOW_LINKS)) moveIfPresent(isolated(key), path(key));
    }

    @Override
    public void purge(String key) throws IOException {
        Files.deleteIfExists(isolated(key));
        if (!Files.notExists(path(key), LinkOption.NOFOLLOW_LINKS)) throw new IOException("Image still present");
    }

    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(path(key));
    }
}
