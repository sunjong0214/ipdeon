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

    private final ImageOperations operations;

    public ImageUploadService(ImageStorage storage, ImageDeletionService deletions, ImageOperations operations) {
        this.storage = storage;
        this.deletions = deletions;
        this.operations = operations;
    }

    public String save(long memberId, ImageValidator.Photo image) {
        String key = UUID.randomUUID().toString().replace("-", "") + "." + image.extension();
        var cleanup = new TransactionSynchronization() {
            boolean collision;

            @Override
            public void afterCompletion(int status) {
                boolean forget = collision;
                try {
                    if (status == STATUS_ROLLED_BACK && !collision) forget = deletions.cleanRollback(memberId, key);
                } finally {
                    operations.finishUpload(key, forget);
                }
            }
        };
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("Upload requires transaction");
        operations.startUpload(memberId, key);
        TransactionSynchronizationManager.registerSynchronization(cleanup);
        try {
            storage.save(key, image.content());
            operations.linked(key);
            return key;
        } catch (FileAlreadyExistsException ex) {
            cleanup.collision = true;
            throw new UncheckedIOException(ex);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
