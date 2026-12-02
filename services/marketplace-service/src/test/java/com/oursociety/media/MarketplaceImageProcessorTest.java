package com.oursociety.media;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class MarketplaceImageProcessorTest {
    private final MarketplaceImageProcessor processor = new MarketplaceImageProcessor();

    @Test
    void decodesAndReencodesPngAsMetadataFreeJpeg() throws Exception {
        ByteArrayOutputStream source = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB), "png", source);
        var result = processor.process(source.toByteArray(), "image/png");
        assertEquals("image/jpeg", result.contentType());
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(result.bytes()));
        assertEquals(40, decoded.getWidth());
        assertEquals(20, decoded.getHeight());
    }

    @Test
    void rejectsContentTypeSpoofAndOversizedSource() throws Exception {
        ByteArrayOutputStream source = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", source);
        assertThrows(ResponseStatusException.class, () -> processor.process(source.toByteArray(), "image/jpeg"));
        assertThrows(ResponseStatusException.class, () -> processor.process(new byte[MarketplaceImageProcessor.MAX_UPLOAD_BYTES + 1], "image/png"));
        assertThrows(ResponseStatusException.class, () -> processor.process(new byte[]{1, 2, 3}, "image/png"));
    }
}
