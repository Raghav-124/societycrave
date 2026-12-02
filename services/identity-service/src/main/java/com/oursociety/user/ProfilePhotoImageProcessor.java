package com.oursociety.user;

import org.glavo.webp.WebPFrame;
import org.glavo.webp.WebPImageReader;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.Semaphore;

/** Decodes a bounded image and emits a metadata-free JPEG thumbnail before it reaches persistence. */
@Component
public class ProfilePhotoImageProcessor {
    public static final int MAX_UPLOAD_BYTES = 2 * 1024 * 1024;
    private static final int MAX_DIMENSION = 8_192;
    private static final long MAX_PIXELS = 6_000_000L;
    private static final int OUTPUT_EDGE = 512;
    private static final int MAX_OUTPUT_BYTES = 512 * 1024;
    private static final Semaphore DECODERS = new Semaphore(2);

    public ProcessedPhoto process(byte[] source, String declaredType) {
        if (source == null || source.length == 0) throw invalid("Choose a non-empty JPG, PNG or WebP image.");
        if (source.length > MAX_UPLOAD_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Profile photos must be 2 MB or smaller.");
        String detected = detectType(source);
        if (detected == null || !detected.equals(normalizeType(declaredType))) {
            throw invalid("The uploaded file is not a valid JPG, PNG or WebP image.");
        }
        if (!DECODERS.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Photo processing is busy. Try again shortly.");
        try {
            BufferedImage image = detected.equals("image/webp") ? decodeWebp(source) : decodeImageIo(source, detected);
            BufferedImage thumbnail = resize(image);
            byte[] optimized = encodeJpeg(thumbnail);
            if (optimized.length == 0 || optimized.length > MAX_OUTPUT_BYTES) {
                throw invalid("This image could not be optimized to a safe profile-photo size.");
            }
            return new ProcessedPhoto(optimized, "image/jpeg");
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw invalid("The uploaded image is malformed or could not be decoded.");
        } finally {
            DECODERS.release();
        }
    }

    private BufferedImage decodeImageIo(byte[] bytes, String expectedType) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new IOException("Image stream is unavailable");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("No image decoder");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!(expectedType.equals("image/jpeg") && (format.equals("jpeg") || format.equals("jpg")))
                    && !(expectedType.equals("image/png") && format.equals("png"))) throw new IOException("File format mismatch");
                validateDimensions(reader.getWidth(0), reader.getHeight(0));
                BufferedImage image = reader.read(0);
                if (image == null) throw new IOException("Image decoder returned no pixels");
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private BufferedImage decodeWebp(byte[] bytes) throws IOException {
        try (WebPImageReader reader = WebPImageReader.open(new ByteArrayInputStream(bytes))) {
            validateDimensions(reader.getWidth(), reader.getHeight());
            if (reader.isAnimated()) throw new IOException("Animated profile images are not accepted");
            WebPFrame frame = reader.readNextFrame();
            if (frame == null) throw new IOException("WebP contains no image frame");
            BufferedImage image = new BufferedImage(reader.getWidth(), reader.getHeight(), BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, reader.getWidth(), reader.getHeight(), frame.getArgbArray(), 0, reader.getWidth());
            return image;
        }
    }

    private static void validateDimensions(int width, int height) {
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION
            || (long) width * height > MAX_PIXELS) throw invalid("Image dimensions exceed the supported 8,192-pixel edge and 6-megapixel limit.");
    }

    private static BufferedImage resize(BufferedImage source) {
        double scale = Math.min(1d, (double) OUTPUT_EDGE / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage output = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = output.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return output;
    }

    private static byte[] encodeJpeg(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IOException("JPEG encoder unavailable");
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam params = writer.getDefaultWriteParam();
            if (params.canWriteCompressed()) {
                params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                params.setCompressionQuality(0.82f);
            }
            writer.write(null, new IIOImage(image, null, null), params);
            output.flush();
            return bytes.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    private static String detectType(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) return "image/jpeg";
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
            && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a) return "image/png";
        if (bytes.length >= 12 && ascii(bytes, 0, "RIFF") && ascii(bytes, 8, "WEBP")) return "image/webp";
        return null;
    }

    private static boolean ascii(byte[] bytes, int offset, String expected) {
        for (int index = 0; index < expected.length(); index++) if (bytes[offset + index] != expected.charAt(index)) return false;
        return true;
    }

    private static String normalizeType(String type) { return type == null ? "" : type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT); }
    private static ResponseStatusException invalid(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }

    public record ProcessedPhoto(byte[] bytes, String contentType) {}
}
