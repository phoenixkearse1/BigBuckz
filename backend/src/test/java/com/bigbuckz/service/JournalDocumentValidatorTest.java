package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class JournalDocumentValidatorTest {
    JournalDocumentValidator validator = new JournalDocumentValidator();

    private MockMultipartFile file(String name,String mime,byte[] bytes) {
        return new MockMultipartFile("file",name,mime,bytes);
    }

    @Test void pdfSignatureAndFilenameNormalization() {
        var result = validator.validate(file("C:\\fakepath\\receipt.PDF","application/pdf","%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("receipt.PDF",result.filename()); assertEquals("pdf",result.extension());
        assertEquals("application/pdf",result.mime());
    }

    @ParameterizedTest @ValueSource(strings={"png","jpg"})
    void realImagesAreAccepted(String extension) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),extension,out);
        assertEquals(extension,validator.validate(file("receipt."+extension,"application/octet-stream",out.toByteArray())).extension());
    }

    @ParameterizedTest @ValueSource(strings={"docx","xlsx"})
    void officeArchivesRequireMatchingPackageEntries(String extension) throws Exception {
        String main = extension.equals("docx") ? "word/document.xml" : "xl/workbook.xml";
        assertEquals(extension,validator.validate(file("source."+extension,null,zip("[Content_Types].xml",main))).extension());
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source."+extension,null,zip("unrelated.txt"))));
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source."+extension,null,zip("[Content_Types].xml",main,"vbaProject.bin"))));
    }

    @ParameterizedTest @ValueSource(strings={"doc","xls"})
    void legacyOfficeChecksCompoundSignatureAndStreamMarker(String extension) {
        byte[] bytes = new byte[512];
        byte[] header = {(byte)0xD0,(byte)0xCF,0x11,(byte)0xE0,(byte)0xA1,(byte)0xB1,0x1A,(byte)0xE1};
        System.arraycopy(header,0,bytes,0,header.length);
        byte[] stream = (extension.equals("doc") ? "WordDocument" : "Workbook").getBytes(StandardCharsets.UTF_16LE);
        System.arraycopy(stream,0,bytes,64,stream.length);
        assertEquals(extension,validator.validate(file("legacy."+extension,null,bytes)).extension());
        bytes[0]=0;
        assertThrows(JournalOperationException.class,() -> validator.validate(file("legacy."+extension,null,bytes)));
    }

    @Test void csvAcceptsUtf8AndRejectsBinaryAndInvalidEncoding() {
        validator.validate(file("source.csv","text/csv","name,amount\nCoffee,10.25".getBytes(StandardCharsets.UTF_8)));
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.csv","text/csv",new byte[]{0,1,2})));
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.csv","text/csv",new byte[]{(byte)0xFF})));
    }

    @ParameterizedTest @ValueSource(strings={"exe","zip","html","docm","xlsm"})
    void unsupportedExtensionsRejected(String extension) {
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source."+extension,null,new byte[]{1,2,3})));
    }

    @Test void spoofedMimeAndContentAreRejected() {
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.pdf","image/png","%PDF-1.7 %%EOF".getBytes(StandardCharsets.US_ASCII))));
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.png","image/png","not an image".getBytes(StandardCharsets.US_ASCII))));
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.pdf","application/pdf","not a PDF".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test void emptyOversizedAndUnsafeNamesFail() {
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.csv",null,new byte[0])));
        assertThrows(JournalOperationException.class,() -> validator.validate(file("bad\r\n.csv",null,new byte[]{65})));
        var ex = assertThrows(JournalOperationException.class,() -> validator.validate(file("source.csv",null,new byte[JournalDocumentValidator.MAX_BYTES+1])));
        assertEquals(413,ex.getStatus().value());
    }

    @Test void actualReadIsBoundedEvenWhenReportedSizeIsWrong() {
        var lying = new MockMultipartFile("file","source.csv","text/csv",new byte[JournalDocumentValidator.MAX_BYTES+1]) {
            @Override public long getSize() { return 1; }
        };
        assertEquals(413,assertThrows(JournalOperationException.class,() -> validator.validate(lying)).getStatus().value());
    }

    @Test void expandedOfficeArchiveHasABoundedLimit() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml")); zip.write(new byte[]{1}); zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            byte[] block = new byte[1024*1024];
            for (int i=0;i<41;i++) zip.write(block);
            zip.closeEntry();
        }
        assertThrows(JournalOperationException.class,() -> validator.validate(file("source.docx",null,out.toByteArray())));
    }

    private byte[] zip(String... names) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name)); zip.write("<test/>".getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
