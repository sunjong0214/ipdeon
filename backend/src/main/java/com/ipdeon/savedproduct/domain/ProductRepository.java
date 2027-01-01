package com.ipdeon.savedproduct.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface ProductRepository {
    record Created(long id, List<Long> sizeIds) {}

    interface Locked {
        String imageKey();
        void apply(Product product, String imageKey, boolean sizesChanged);
        void delete();
    }

    Optional<Locked> lockActive(long memberId, long productId);
    boolean lockPurchaseSource(long memberId, long productId, long sizeId);
    void editSizes(long productId, boolean categoryChanged, Set<Long> removed,
                   Map<Long, ProductSize> changed, List<ProductSize> added);

    Created insert(long memberId, Product product, String imageKey);
    Optional<String> imageKey(long memberId, long productId);
}
