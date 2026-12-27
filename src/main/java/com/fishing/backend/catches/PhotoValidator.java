package com.fishing.backend.catches;

import com.fishing.backend.common.FieldValidationException;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

final class PhotoValidator {
    static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final long MAX_PIXELS = 40_000_000L;

    private PhotoValidator() {}

    static ValidatedPhoto validate(MultipartFile file) {
        if (file == null || file.isEmpty()) throw invalid("Добавьте фотографию улова.");
        if (file.getSize() > MAX_BYTES) throw invalid("Размер фотографии не должен превышать 10 МБ.");
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0 || bytes.length > MAX_BYTES) throw invalid("Некорректный размер фотографии.");
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw invalid("Выберите корректное изображение JPEG или PNG.");
                ImageReader reader = readers.next();
                try {
                    String mime = switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                        case "jpeg", "jpg" -> "image/jpeg";
                        case "png" -> "image/png";
                        default -> throw invalid("Поддерживаются только JPEG и PNG.");
                    };
                    if (!mime.equalsIgnoreCase(file.getContentType())) throw invalid("Тип файла не соответствует содержимому изображения.");
                    reader.setInput(input, true, true);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS)
                        throw invalid("Разрешение фотографии слишком велико (максимум 40 Мп).");
                    // Decode, not just extension/signature: reject unreadable files.
                    if (reader.read(0) == null) throw invalid("Не удалось прочитать изображение.");
                    return new ValidatedPhoto(bytes, mime, width, height);
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw invalid("Не удалось прочитать изображение JPEG или PNG.");
        }
    }

    private static FieldValidationException invalid(String message) {
        return new FieldValidationException("photo", message);
    }

    record ValidatedPhoto(byte[] bytes, String contentType, int width, int height) {}
}
