package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.ZipInputStream;

@Component
public class JournalDocumentValidator {
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final Map<String,String> TYPES = Map.of(
        "pdf","application/pdf","doc","application/msword",
        "docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls","application/vnd.ms-excel","xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "csv","text/csv","jpg","image/jpeg","jpeg","image/jpeg","png","image/png");

    public record ValidatedDocument(String filename, String extension, String mime, byte[] bytes) {}

    public ValidatedDocument validate(MultipartFile file) {
        if (file == null || file.isEmpty()) throw invalid();
        if (file.getSize() > MAX_BYTES) throw new JournalOperationException(HttpStatus.PAYLOAD_TOO_LARGE,"ATTACHMENT_SIZE");
        String filename = file.getOriginalFilename();
        if (filename == null) throw invalid();
        filename = filename.replace('\\','/');
        filename = filename.substring(filename.lastIndexOf('/') + 1).trim();
        if (filename.isEmpty() || filename.length() > 255 || filename.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        int dot = filename.lastIndexOf('.');
        String extension = dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mime = TYPES.get(extension);
        if (mime == null) throw invalid();
        String claimed = file.getContentType();
        if (claimed != null && !claimed.isBlank() && !claimed.equalsIgnoreCase("application/octet-stream")
            && !claimed.split(";",2)[0].trim().equalsIgnoreCase(mime)) throw invalid();
        try (var input = file.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new JournalOperationException(HttpStatus.PAYLOAD_TOO_LARGE,"ATTACHMENT_SIZE");
            if (bytes.length == 0 || !matches(extension,bytes)) throw invalid();
            return new ValidatedDocument(filename,extension,mime,bytes);
        } catch (IOException | IllegalArgumentException ex) { throw invalid(); }
    }

    private boolean matches(String extension, byte[] bytes) throws IOException {
        return switch (extension) {
            case "pdf" -> starts(bytes,new byte[]{'%','P','D','F','-'})
                && new String(bytes,Math.max(0,bytes.length-1024),Math.min(1024,bytes.length),StandardCharsets.ISO_8859_1).contains("%%EOF");
            case "doc","xls" -> starts(bytes,new byte[]{(byte)0xD0,(byte)0xCF,0x11,(byte)0xE0,(byte)0xA1,(byte)0xB1,0x1A,(byte)0xE1})
                && legacyStream(bytes,extension);
            case "docx","xlsx" -> officeZip(bytes,extension);
            case "png","jpg","jpeg" -> image(bytes,extension);
            case "csv" -> csv(bytes);
            default -> false;
        };
    }

    private boolean starts(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(Arrays.copyOf(bytes,prefix.length),prefix);
    }

    private boolean legacyStream(byte[] bytes, String extension) {
        // Legacy Office uses OLE compound files; check the format's expected stream marker.
        String streams = new String(bytes,StandardCharsets.UTF_16LE);
        return extension.equals("doc") ? streams.contains("WordDocument") : streams.contains("Workbook") || streams.contains("Book");
    }

    private boolean officeZip(byte[] bytes, String extension) throws IOException {
        if (!starts(bytes,new byte[]{'P','K',3,4})) return false;
        boolean types = false, main = false;
        int entries = 0;
        long expanded = 0;
        byte[] buffer = new byte[8192];
        Set<String> names = new HashSet<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (++entries > 1000 || !names.add(name) || name.startsWith("/") || name.contains("..")
                    || name.contains("\\") || name.toLowerCase(Locale.ROOT).endsWith("vbaproject.bin")) return false;
                types |= name.equals("[Content_Types].xml");
                main |= name.equals(extension.equals("docx") ? "word/document.xml" : "xl/workbook.xml");
                for (int n; (n = zip.read(buffer)) != -1;) {
                    expanded += n;
                    if (expanded > 40L * 1024 * 1024) return false;
                }
            }
        }
        return types && main;
    }

    private boolean image(byte[] bytes, String extension) throws IOException {
        boolean png = extension.equals("png");
        if (!starts(bytes,png ? new byte[]{(byte)137,80,78,71,13,10,26,10} : new byte[]{(byte)255,(byte)216,(byte)255})) return false;
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return false;
            var reader = readers.next();
            try {
                reader.setInput(input,true,true);
                long pixels = (long)reader.getWidth(0) * reader.getHeight(0);
                return pixels > 0 && pixels <= 20_000_000 && reader.read(0) != null;
            } finally { reader.dispose(); }
        }
    }

    private boolean csv(byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            return !text.isBlank() && text.codePoints().noneMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t');
        } catch (CharacterCodingException ex) { return false; }
    }

    private JournalOperationException invalid() {
        return new JournalOperationException(HttpStatus.BAD_REQUEST,"ATTACHMENT_TYPE");
    }
}
