package com.fishing.backend.catches;

import com.fishing.backend.common.FieldValidationException;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.geom.AffineTransform;
import java.io.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

// Re-encode pixels without copying any original EXIF, XMP, text chunks or appended bytes.
// Keep correct visual orientation before removing EXIF.
final class PhotoSanitizer {
    private PhotoSanitizer() {}

    static PhotoValidator.ValidatedPhoto sanitize(PhotoValidator.ValidatedPhoto photo, int orientation) {
        try {
            BufferedImage input;
            try (var source = new MemoryCacheImageInputStream(new ByteArrayInputStream(photo.bytes()))) {
                var readers=ImageIO.getImageReaders(source);
                if (!readers.hasNext()) throw invalid();
                var reader=readers.next();
                try { reader.setInput(source,true,true); input=reader.read(0); }
                finally { reader.dispose(); }
            }
            if (input==null) throw invalid();
            boolean jpeg = "image/jpeg".equals(photo.contentType());
            int w=input.getWidth(), h=input.getHeight();
            int type=jpeg ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;
            boolean rotated=orientation>=5 && orientation<=8;
            BufferedImage clean=new BufferedImage(rotated?h:w, rotated?w:h, type);
            AffineTransform transform=switch (orientation) {
                case 2 -> new AffineTransform(-1,0,0,1,w,0);
                case 3 -> new AffineTransform(-1,0,0,-1,w,h);
                case 4 -> new AffineTransform(1,0,0,-1,0,h);
                case 5 -> new AffineTransform(0,1,1,0,0,0);
                case 6 -> new AffineTransform(0,1,-1,0,h,0);
                case 7 -> new AffineTransform(0,-1,-1,0,h,w);
                case 8 -> new AffineTransform(0,-1,1,0,0,w);
                default -> new AffineTransform();
            };
            Graphics2D g=clean.createGraphics();
            try { g.drawImage(input, transform, null); } finally { g.dispose(); input.flush(); }
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            ImageWriter writer=ImageIO.getImageWritersByFormatName(jpeg?"jpeg":"png").next();
            try (var output=new MemoryCacheImageOutputStream(bytes)) {
                writer.setOutput(output);
                var param=writer.getDefaultWriteParam();
                if (jpeg) {
                    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    param.setCompressionQuality(0.92f);
                }
                writer.write(null, new IIOImage(clean,null,null),param);
                output.flush();
            } finally { writer.dispose(); clean.flush(); }
            if (bytes.size()==0 || bytes.size()>PhotoValidator.MAX_BYTES)
                throw new FieldValidationException("photo", "После удаления метаданных размер фото превышает 10 МБ. Выберите фото меньшего размера.");
            return new PhotoValidator.ValidatedPhoto(bytes.toByteArray(), photo.contentType(),
                    rotated?h:w, rotated?w:h);
        } catch (IOException | IllegalArgumentException ex) { throw invalid(); }
    }
    private static FieldValidationException invalid() {
        return new FieldValidationException("photo", "Не удалось безопасно обработать изображение.");
    }
}
