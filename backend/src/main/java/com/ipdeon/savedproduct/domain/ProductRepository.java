package com.ipdeon.savedproduct.domain;

import java.util.List;
import java.util.Optional;

public interface ProductRepository {
    record Created(long id, List<Long> sizeIds) {}

    Created insert(long memberId, Product product, String imageKey);
    Optional<String> imageKey(long memberId, long productId);
}
