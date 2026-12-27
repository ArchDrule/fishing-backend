package com.fishing.backend.catches;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.*;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PhotoMetadataTest {
    @Test
    void explicitOffsetOrRegionalTimeAreParsedAndInvalidDatesIgnored() {
        assertThat(PhotoMetadata.parseDate("2025:12:20 12:00:00","+03:00")).isEqualTo(Instant.parse("2025-12-20T09:00:00Z"));
        assertThat(PhotoMetadata.parseDate("2025:12:20 12:00:00",null)).isEqualTo(Instant.parse("2025-12-20T07:00:00Z"));
        assertThat(PhotoMetadata.parseDate("2025:02:30 12:00:00",null)).isNull();
        assertThat(PhotoMetadata.parseDate("9999:01:01 12:00:00",null)).isNull();
    }

    @Test
    void stripsPngTextAndNormalizesOrientation() throws Exception {
        var image=new BufferedImage(4,3,BufferedImage.TYPE_INT_RGB);
        image.setRGB(1,1,0x33ff00);
        var writer=ImageIO.getImageWritersByFormatName("png").next();
        var out=new ByteArrayOutputStream();
        try (var stream=new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            var param=writer.getDefaultWriteParam();
            var meta=writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image),param);
            var root=new IIOMetadataNode("javax_imageio_png_1.0");
            var text=new IIOMetadataNode("tEXt");
            var entry=new IIOMetadataNode("tEXtEntry");
            entry.setAttribute("keyword","Comment");
            entry.setAttribute("value","private-gps-test");
            text.appendChild(entry); root.appendChild(text);
            meta.mergeTree("javax_imageio_png_1.0",root);
            writer.write(null,new javax.imageio.IIOImage(image,null,meta),param);
            stream.flush();
        } finally { writer.dispose(); }
        byte[] source=out.toByteArray();
        assertThat(new String(source,java.nio.charset.StandardCharsets.ISO_8859_1)).contains("private-gps-test");
        var photo=PhotoValidator.validate(new MockMultipartFile("photo","photo.png","image/png",source));
        var clean=PhotoSanitizer.sanitize(photo,6);
        assertThat(new String(clean.bytes(),java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain("private-gps-test");
        assertThat(clean.width()).isEqualTo(3);
        assertThat(clean.height()).isEqualTo(4);
        var result=ImageIO.read(new ByteArrayInputStream(clean.bytes()));
        assertThat(result.getRGB(1,1)).isEqualTo(image.getRGB(1,1));
    }
}
