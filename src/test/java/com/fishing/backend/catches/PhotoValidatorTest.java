package com.fishing.backend.catches;

import com.fishing.backend.common.FieldValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.*;

class PhotoValidatorTest {
    private byte[] image(String format) throws Exception {
        var stream = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(12, 8, BufferedImage.TYPE_INT_RGB), format, stream);
        return stream.toByteArray();
    }

    @Test
    void acceptsRealImagesAndChecksDimensions() throws Exception {
        byte[] png = image("png");
        var result = PhotoValidator.validate(new MockMultipartFile("photo", "test.png", "image/png", png));
        assertThat(result.bytes()).isEqualTo(png);
        assertThat(result.width()).isEqualTo(12);
        assertThat(result.height()).isEqualTo(8);
        var jpeg = PhotoValidator.validate(new MockMultipartFile("photo", "test.jpg", "image/jpeg", image("jpeg")));
        assertThat(jpeg.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void rejectsMissingInvalidAndOversizedPhoto() throws Exception {
        assertThatThrownBy(() -> PhotoValidator.validate(null)).isInstanceOf(FieldValidationException.class);
        assertThatThrownBy(() -> PhotoValidator.validate(new MockMultipartFile("photo", "test.png", "image/png", new byte[]{1, 2, 3})))
                .isInstanceOf(FieldValidationException.class);
        assertThatThrownBy(() -> PhotoValidator.validate(new MockMultipartFile("photo", "test.jpg", "image/jpeg", image("png"))))
                .isInstanceOf(FieldValidationException.class);
        assertThatThrownBy(() -> PhotoValidator.validate(new MockMultipartFile("photo", "test.png", "image/png", new byte[(int)PhotoValidator.MAX_BYTES + 1])))
                .isInstanceOf(FieldValidationException.class);
    }
}
