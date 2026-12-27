package com.ipdeon.image.application;

import java.io.IOException;

public interface ImageStorage {
    void save(String key, byte[] content) throws IOException;
    byte[] read(String key) throws IOException;
    void delete(String key) throws IOException;
}
