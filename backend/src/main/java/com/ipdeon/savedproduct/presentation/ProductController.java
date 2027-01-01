package com.ipdeon.savedproduct.presentation;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;

import com.ipdeon.image.application.ImageValidator;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.savedproduct.application.ProductDeleteService;
import com.ipdeon.savedproduct.application.ProductQueryRepository;
import com.ipdeon.savedproduct.application.ProductQueryService;
import com.ipdeon.savedproduct.application.ProductUpdateService;
import com.ipdeon.savedproduct.application.ProductService;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;

@RestController
public class ProductController {
    private static final String PATH = "/api/v1/saved-products";
    private final ProductService products;
    private final ProductQueryService queries;
    private final ProductUpdateService updates;
    private final ProductDeleteService deletions;

    public ProductController(ProductService products, ProductQueryService queries,
                             ProductUpdateService updates, ProductDeleteService deletions) {
        this.updates = updates;
        this.deletions = deletions;
        this.products = products;
        this.queries = queries;
    }

    @GetMapping(PATH)
    ResponseEntity<ProductList> list(@AuthenticationPrincipal OAuth2User user) {
        var items = queries.list(user.getAttribute("memberId")).stream()
                .map(p -> new Summary(p.id(), p.name(), p.category(), p.brand(), p.price(),
                        imageUrl(p.id(), p.hasImage()), p.sizeLabels()))
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ProductList(items));
    }

    @GetMapping(PATH + "/{productId}")
    ResponseEntity<SavedProduct> detail(@AuthenticationPrincipal OAuth2User user, @PathVariable long productId) {
        return response(queries.detail(user.getAttribute("memberId"), productId));
    }

    private ResponseEntity<SavedProduct> response(ProductQueryRepository.Detail p) {
        var sizes = p.sizes().stream().map(s -> new Size(s.id(), s.label(), s.measurements().values())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new SavedProduct(p.id(), p.name(), p.category(), p.brand(), p.productUrl(), p.price(),
                        imageUrl(p.id(), p.hasImage()), sizes));
    }

    private static String imageUrl(long id, boolean hasImage) {
        return hasImage ? PATH + "/" + id + "/image" : null;
    }

    @PostMapping(value = PATH, consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<SavedProduct> create(@AuthenticationPrincipal OAuth2User user,
                                        @RequestBody ProductCreateRequest input) {
        return save(user, input, null);
    }

    @PostMapping(value = PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<SavedProduct> createWithPhoto(@AuthenticationPrincipal OAuth2User user,
            @RequestPart("data") ProductCreateRequest input, @RequestPart("image") Part image,
            HttpServletRequest request) throws IOException, ServletException {
        return save(user, input, photo(image, request));
    }

    @PatchMapping(value = PATH + "/{productId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<SavedProduct> update(@AuthenticationPrincipal OAuth2User user, @PathVariable long productId,
                                        @RequestBody ProductPatchRequest input) {
        return update(user, productId, input, null);
    }

    @PatchMapping(value = PATH + "/{productId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<SavedProduct> updateWithPhoto(@AuthenticationPrincipal OAuth2User user, @PathVariable long productId,
            @RequestPart("data") ProductPatchRequest input, @RequestPart("image") Part image,
            HttpServletRequest request) throws IOException, ServletException {
        return update(user, productId, input, photo(image, request));
    }

    private ResponseEntity<SavedProduct> update(OAuth2User user, long id, ProductPatchRequest input, Photo photo) {
        requireId(id);
        return response(updates.update(user.getAttribute("memberId"), id, input.toChanges(), photo, input.removeImage));
    }

    @DeleteMapping(PATH + "/{productId}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal OAuth2User user, @PathVariable long productId) {
        requireId(productId);
        deletions.delete(user.getAttribute("memberId"), productId);
        return ResponseEntity.noContent().build();
    }

    private static void requireId(long id) {
        if (id < 1) throw new InvalidClothing("productId", "상품 ID는 양수여야 해요.");
    }

    private Photo photo(Part image, HttpServletRequest request) throws IOException, ServletException {
        if (request.getParts().size() != 2 || image.getSize() == 0) {
            throw new InvalidClothing("image", "상품 정보와 사진 한 장을 함께 보내 주세요.");
        }
        if (image.getSize() > ImageValidator.MAX_BYTES) throw new ImageValidator.TooLarge();
        try (var stream = image.getInputStream()) {
            return ImageValidator.validate(stream.readNBytes(ImageValidator.MAX_BYTES + 1), image.getContentType());
        }
    }

    private ResponseEntity<SavedProduct> save(OAuth2User user, ProductCreateRequest input, Photo photo) {
        var product = input.toDomain();
        var saved = products.create(user.getAttribute("memberId"), product, photo);
        var path = PATH + "/" + saved.id();
        var sizes = new ArrayList<Size>();
        for (var size : product.sizes()) {
            sizes.add(new Size(saved.sizeIds().get(sizes.size()), size.label(), size.measurements().values()));
        }
        return ResponseEntity.created(URI.create(path)).cacheControl(CacheControl.noStore()).body(
                new SavedProduct(saved.id(), product.name(), product.category(), product.brand(), product.productUrl(),
                        product.price(), imageUrl(saved.id(), photo != null), sizes));
    }

    @GetMapping(PATH + "/{productId}/image")
    ResponseEntity<byte[]> image(@AuthenticationPrincipal OAuth2User user, @PathVariable long productId) {
        requireId(productId);
        var photo = products.image(user.getAttribute("memberId"), productId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(photo.contentType())).body(photo.content());
    }

    record ProductList(List<Summary> items) {}
    record Summary(long id, String name, Category category, String brand, Integer price,
                   String imageUrl, List<String> sizeLabels) {}
    record SavedProduct(long id, String name, Category category, String brand, String productUrl,
                        Integer price, String imageUrl, List<Size> sizes) {}
    record Size(long id, String sizeLabel, Map<String, BigDecimal> measurements) {}
}
