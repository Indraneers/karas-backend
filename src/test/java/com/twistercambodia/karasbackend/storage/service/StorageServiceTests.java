package com.twistercambodia.karasbackend.storage.service;

import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class StorageServiceTests {
    private MinioClient minioClient;

    private StorageService storageService;

    @BeforeEach
    public void setup() throws Exception {
        this.minioClient = mock(MinioClient.class);
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);

        this.storageService = new StorageService(minioClient);
        ReflectionTestUtils.setField(storageService, "bucketName", "karas-bucket");
    }

    private PutObjectArgs upload(String fileName, InputStream inputStream) throws Exception {
        storageService.uploadFile(fileName, inputStream);
        ArgumentCaptor<PutObjectArgs> captor = ArgumentCaptor.forClass(PutObjectArgs.class);
        verify(minioClient).putObject(captor.capture());
        return captor.getValue();
    }

    private InputStream resource(String name) {
        return getClass().getClassLoader().getResourceAsStream(name);
    }

    @Test
    void uploadFile_jpeg_detectsImageJpeg() throws Exception {
        PutObjectArgs args = upload("/units/abc.jpg", resource("256x256.jpg"));

        assertEquals("image/jpeg", args.contentType());
        assertEquals("karas-bucket", args.bucket());
        assertEquals("units/abc.jpg", args.object());
        assertEquals(resource("256x256.jpg").readAllBytes().length, args.objectSize());
    }

    @Test
    void uploadFile_png_detectsImagePng() throws Exception {
        PutObjectArgs args = upload("/units/abc.png", resource("256x256.png"));

        assertEquals("image/png", args.contentType());
    }

    @Test
    void uploadFile_contentWinsOverMisleadingExtension() throws Exception {
        // a PNG uploaded with a .jpg name is stored as what it really is
        PutObjectArgs args = upload("/units/abc.jpg", resource("256x256.png"));

        assertEquals("image/png", args.contentType());
    }

    @Test
    void uploadFile_htmlNamedAsImage_isNotServedAsImage() throws Exception {
        byte[] html = "<html><body><script>alert(1)</script></body></html>".getBytes(StandardCharsets.UTF_8);

        PutObjectArgs args = upload("/units/abc.png", new ByteArrayInputStream(html));

        assertFalse(args.contentType().startsWith("image/"), args.contentType());
    }

    @Test
    void uploadFile_skipsBucketChecksWhenCreationDisabled() throws Exception {
        ReflectionTestUtils.setField(storageService, "createBucket", false);

        storageService.uploadFile("/a.png", resource("256x256.png"));

        verify(minioClient, never()).bucketExists(any(BucketExistsArgs.class));
        verify(minioClient, never()).makeBucket(any(MakeBucketArgs.class));
        verify(minioClient, times(1)).putObject(any(PutObjectArgs.class));
    }

    @Test
    void uploadFile_createsBucketOnlyOnceWhenMissing() throws Exception {
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);

        storageService.uploadFile("/a.png", resource("256x256.png"));
        storageService.uploadFile("/b.png", resource("256x256.png"));

        verify(minioClient, times(1)).bucketExists(any(BucketExistsArgs.class));
        verify(minioClient, times(1)).makeBucket(any(MakeBucketArgs.class));
        verify(minioClient, times(2)).putObject(any(PutObjectArgs.class));
    }

    @Test
    void uploadFile_storageFailure_isWrapped() throws Exception {
        when(minioClient.putObject(any(PutObjectArgs.class))).thenThrow(new IllegalStateException("down"));

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> storageService.uploadFile("/a.png", resource("256x256.png"))
        );
        assertTrue(exception.getMessage().contains("down"));
    }

    @Test
    void generatePresignedUrl_stripsLeadingSlashAndUsesExpiry() throws Exception {
        when(minioClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class))).thenReturn("https://signed");

        String url = storageService.generatePresignedUrl("/units/abc.png", Duration.ofHours(1));

        ArgumentCaptor<GetPresignedObjectUrlArgs> captor = ArgumentCaptor.forClass(GetPresignedObjectUrlArgs.class);
        verify(minioClient).getPresignedObjectUrl(captor.capture());
        assertEquals("https://signed", url);
        assertEquals("units/abc.png", captor.getValue().object());
        assertEquals(3600, captor.getValue().expiry());
    }

    @Test
    void deleteFile_removesObject() throws Exception {
        storageService.deleteFile("/units/abc.png");

        ArgumentCaptor<RemoveObjectArgs> captor = ArgumentCaptor.forClass(RemoveObjectArgs.class);
        verify(minioClient).removeObject(captor.capture());
        assertEquals("units/abc.png", captor.getValue().object());
    }

    @Test
    void getExtension_handlesEdgeCases() {
        assertEquals("png", StorageService.getExtension("/units/abc.png"));
        assertEquals("gz", StorageService.getExtension("archive.tar.gz"));
        assertEquals("", StorageService.getExtension("no-extension"));
        assertNull(StorageService.getExtension(null));
    }
}
