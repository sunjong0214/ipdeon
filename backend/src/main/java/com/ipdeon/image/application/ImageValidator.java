package com.ipdeon.image.application;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

public final class ImageValidator {
    public static final int MAX_BYTES = 5 * 1024 * 1024;

    public record Photo(byte[] content, String contentType) {
        String extension() {
            return switch (contentType) {
                case "image/jpeg" -> "jpg";
                case "image/png" -> "png";
                case "image/webp" -> "webp";
                default -> throw new UnsupportedImage();
            };
        }
    }

    public static class UnsupportedImage extends RuntimeException {}
    public static class TooLarge extends RuntimeException {}

    private ImageValidator() {}

    public static String detectType(byte[] bytes) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unreadable stored image");
            var reader = readers.next();
            try {
                String type = "image/" + reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!type.equals("image/jpeg") && !type.equals("image/png") && !type.equals("image/webp")) {
                    throw new IOException("Unexpected stored image type");
                }
                return type;
            } finally {
                reader.dispose();
            }
        }
    }

    public static Photo validate(byte[] bytes, String declaredType) {
        return validateWithWidth(bytes, declaredType).photo();
    }

    public record ValidatedImage(Photo photo, int width) {}

    public static ValidatedImage validateWithWidth(byte[] bytes, String declaredType) {
        if (bytes.length > MAX_BYTES) throw new TooLarge();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new UnsupportedImage();
            var reader = readers.next();
            try {
                String type = "image/" + reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!type.equalsIgnoreCase(declaredType)) throw new UnsupportedImage();
                var photo = new Photo(bytes, type);
                photo.extension();
                if (type.equals("image/webp") && (bytes.length < 12 ||
                        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(4) != bytes.length - 8)) {
                    throw new UnsupportedImage();
                }
                reader.setInput(input, true, true);
                if (type.equals("image/jpeg") && !hasJpegEnd(bytes)) throw new UnsupportedImage();
                if (type.equals("image/png")) checkPngChunks(bytes);
                var params = reader.getDefaultReadParam();
                // 검증용 디코딩 결과는 축소하고 저장할 원본 바이트는 변경하지 않는다.
                int width = reader.getWidth(0);
                int step = Math.max(width, reader.getHeight(0)) / 2048 + 1;
                params.setSourceSubsampling(step, step, 0, 0);
                reader.read(0, params);
                return new ValidatedImage(photo, width);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            throw new UnsupportedImage();
        }
    }

    // PNG 디코더는 마지막 픽셀 뒤에 잘린 청크나 잘못된 CRC를 무시할 수 있다.
    private static void checkPngChunks(byte[] bytes) {
        var data = ByteBuffer.wrap(bytes);
        data.position(8);
        var crc = new CRC32();
        while (data.remaining() >= 12) {
            int length = data.getInt();
            if (length < 0 || length > data.remaining() - 8) throw new UnsupportedImage();
            crc.reset();
            crc.update(bytes, data.position(), length + 4);
            int type = data.getInt();
            data.position(data.position() + length);
            if ((int) crc.getValue() != data.getInt()) throw new UnsupportedImage();
            if (type == 0x49454e44 && length == 0) return; // IEND
        }
        throw new UnsupportedImage();
    }

    // ImageIO는 중간에 잘린 JPEG도 경고만 남기고 일부 픽셀을 반환할 수 있다.
    private static boolean hasJpegEnd(byte[] bytes) {
        for (int i = bytes.length - 1; i > 0; i--) {
            if (bytes[i] == (byte) 0xd9 && bytes[i - 1] == (byte) 0xff) return true;
        }
        return false;
    }
}
