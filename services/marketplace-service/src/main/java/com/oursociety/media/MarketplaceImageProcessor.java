package com.oursociety.media;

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

/** Bounds image decoding and emits a metadata-free JPEG for persistent Marketplace storage. */
@Component
public class MarketplaceImageProcessor {
    public static final int MAX_UPLOAD_BYTES = 2 * 1024 * 1024;
    private static final int MAX_EDGE = 8192;
    private static final long MAX_PIXELS = 6_000_000L;
    private static final int OUTPUT_EDGE = 1200;
    private static final int MAX_OUTPUT_BYTES = 512 * 1024;
    private static final Semaphore DECODERS = new Semaphore(2);

    public ProcessedImage process(byte[] source, String declaredType) {
        if (source == null || source.length == 0) throw invalid("Choose a JPG, PNG or static WebP image.");
        if (source.length > MAX_UPLOAD_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Images must be 2 MiB or smaller.");
        String detected = detectType(source);
        if (detected == null || !detected.equals(normalize(declaredType))) throw invalid("The file content is not a valid JPG, PNG or WebP image.");
        if (!DECODERS.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Image processing is busy. Try again shortly.");
        try {
            BufferedImage decoded = detected.equals("image/webp") ? decodeWebp(source) : decodeImageIo(source, detected);
            byte[] output = encodeJpeg(resize(decoded));
            if (output.length == 0 || output.length > MAX_OUTPUT_BYTES) throw invalid("This image could not be optimized to the supported size.");
            return new ProcessedImage(output, "image/jpeg");
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw invalid("The image is malformed or could not be safely decoded.");
        } finally {
            DECODERS.release();
        }
    }

    private static BufferedImage decodeImageIo(byte[] bytes, String type) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new IOException("Image stream unavailable");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("No image reader");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!(type.equals("image/jpeg") && (format.equals("jpeg") || format.equals("jpg")))
                    && !(type.equals("image/png") && format.equals("png"))) throw new IOException("Image type mismatch");
                checkDimensions(reader.getWidth(0), reader.getHeight(0));
                BufferedImage image = reader.read(0);
                if (image == null) throw new IOException("Empty decoded image");
                return image;
            } finally { reader.dispose(); }
        }
    }

    private static BufferedImage decodeWebp(byte[] bytes) throws IOException {
        try (WebPImageReader reader = WebPImageReader.open(new ByteArrayInputStream(bytes))) {
            checkDimensions(reader.getWidth(), reader.getHeight());
            if (reader.isAnimated()) throw new IOException("Animated WebP is unsupported");
            WebPFrame frame = reader.readNextFrame();
            if (frame == null) throw new IOException("WebP has no frame");
            BufferedImage image = new BufferedImage(reader.getWidth(), reader.getHeight(), BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, reader.getWidth(), reader.getHeight(), frame.getArgbArray(), 0, reader.getWidth());
            return image;
        }
    }

    private static void checkDimensions(int width, int height) {
        if (width < 1 || height < 1 || width > MAX_EDGE || height > MAX_EDGE || (long) width * height > MAX_PIXELS) {
            throw invalid("Image dimensions must fit within an 8,192-pixel edge and six-megapixel limit.");
        }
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
        } finally { graphics.dispose(); }
        return output;
    }

    private static byte[] encodeJpeg(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IOException("JPEG encoder unavailable");
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam options = writer.getDefaultWriteParam();
            if (options.canWriteCompressed()) {
                options.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                options.setCompressionQuality(.84f);
            }
            writer.write(null, new IIOImage(image, null, null), options);
            output.flush();
            return bytes.toByteArray();
        } finally { writer.dispose(); }
    }

    private static String detectType(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255) return "image/jpeg";
        if (bytes.length >= 8 && (bytes[0] & 255) == 137 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
            && bytes[4] == 13 && bytes[5] == 10 && bytes[6] == 26 && bytes[7] == 10) return "image/png";
        if (bytes.length >= 12 && ascii(bytes, 0, "RIFF") && ascii(bytes, 8, "WEBP")) return "image/webp";
        return null;
    }

    private static boolean ascii(byte[] bytes, int offset, String value) {
        for (int i = 0; i < value.length(); i++) if (bytes[offset + i] != value.charAt(i)) return false;
        return true;
    }

    private static String normalize(String type) { return type == null ? "" : type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT); }
    private static ResponseStatusException invalid(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }

    public record ProcessedImage(byte[] bytes, String contentType) {}
}
