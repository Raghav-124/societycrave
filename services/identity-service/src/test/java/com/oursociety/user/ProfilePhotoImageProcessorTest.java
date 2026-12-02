package com.oursociety.user;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfilePhotoImageProcessorTest {
    private final ProfilePhotoImageProcessor processor = new ProfilePhotoImageProcessor();

    @Test
    void acceptsAndOptimizesValidPngAsMetadataFreeJpeg() throws Exception {
        var processed = processor.process(png(320, 180), "image/png");

        assertThat(processed.contentType()).isEqualTo("image/jpeg");
        assertThat(processed.bytes()).startsWith((byte) 0xff, (byte) 0xd8, (byte) 0xff);
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(processed.bytes()));
        assertThat(decoded.getWidth()).isEqualTo(320);
        assertThat(decoded.getHeight()).isEqualTo(180);
    }

    @Test
    void acceptsAndResizesValidJpegPhotos() throws Exception {
        var processed = processor.process(jpeg(640, 320), "image/jpeg");
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(processed.bytes()));
        assertThat(decoded.getWidth()).isEqualTo(512);
        assertThat(decoded.getHeight()).isEqualTo(256);
    }

    @Test
    void acceptsAValidStaticWebpImage() {
        // Tiny standards-compliant 1x1 WebP fixture; no user image or external test data is used.
        byte[] webp = Base64.getDecoder().decode("UklGRjQAAABXRUJQVlA4ICgAAACQAQCdASoBAAEAAgA0JaACdLoAA5gA/vJmrrvFpRr/4ILin4p6gAAA");
        var processed = processor.process(webp, "image/webp");
        assertThat(processed.contentType()).isEqualTo("image/jpeg");
        assertThat(processed.bytes()).startsWith((byte) 0xff, (byte) 0xd8, (byte) 0xff);
    }

    @Test
    void rejectsMismatchedMimeMalformedBytesAndOversizedFiles() throws Exception {
        byte[] png = png(10, 10);
        assertThatThrownBy(() -> processor.process(png, "image/jpeg"))
            .hasMessageContaining("not a valid JPG");
        assertThatThrownBy(() -> processor.process("MZ executable".getBytes(), "image/png"))
            .hasMessageContaining("not a valid JPG");
        assertThatThrownBy(() -> processor.process(new byte[ProfilePhotoImageProcessor.MAX_UPLOAD_BYTES + 1], "image/jpeg"))
            .hasMessageContaining("2 MB");
    }

    @Test
    void rejectsDecompressionBombDimensionsBeforeDecodingPixels() throws Exception {
        assertThatThrownBy(() -> processor.process(png(2_500, 2_500), "image/png"))
            .hasMessageContaining("6-megapixel limit");
    }

    private static byte[] png(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(new Color(182, 47, 47));
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    private static byte[] jpeg(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(new Color(182, 47, 47));
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", bytes);
        return bytes.toByteArray();
    }
}
