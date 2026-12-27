package com.ipdeon.image.application;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ImageUploadService {
    private final ImageStorage storage;
    private final ImageDeletionService deletions;

    public ImageUploadService(ImageStorage storage, ImageDeletionService deletions) {
        this.storage = storage;
        this.deletions = deletions;
    }

    public String save(long memberId, ImageValidator.Photo image) {
        String key = UUID.randomUUID().toString().replace("-", "") + "." + image.extension();
        var cleanup = new TransactionSynchronization() {
            boolean collision;

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK && !collision) deletions.cleanRollback(memberId, key);
                if (status == STATUS_UNKNOWN) deletions.checkUncertainUpload(key);
            }
        };
        TransactionSynchronizationManager.registerSynchronization(cleanup);
        try {
            storage.save(key, image.content());
            return key;
        } catch (FileAlreadyExistsException ex) {
            cleanup.collision = true;
            throw new UncheckedIOException(ex);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
