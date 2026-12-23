package com.instancescale.file.service.impl;

import com.instancescale.file.config.MinIOConfigProperties;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * MinIO 删除失败必须向上抛出，非法 URL 不得触发 substring 越界。
 */
class MinIOFileStorageServiceTest {

    private MinioClient minioClient;
    private MinIOFileStorageService service;

    @BeforeEach
    void setUp() {
        minioClient = mock(MinioClient.class);
        MinIOConfigProperties properties = new MinIOConfigProperties();
        properties.setEndpoint("http://localhost:9000");
        properties.setBucket("files");
        service = new MinIOFileStorageService(minioClient, properties);
    }

    @Test
    void deleteInvokesRemoveObject() throws Exception {
        service.delete("http://localhost:9000/files/avatar/a.png");
        verify(minioClient).removeObject(any(RemoveObjectArgs.class));
    }

    @Test
    void deleteFailureThrowsIllegalState() throws Exception {
        doThrow(new RuntimeException("minio-down")).when(minioClient).removeObject(any(RemoveObjectArgs.class));
        assertThatThrownBy(() -> service.delete("http://localhost:9000/files/avatar/a.png"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Failed to delete MinIO object")
                .hasCauseInstanceOf(RuntimeException.class);
    }

    @Test
    void invalidPathRejected() {
        assertThatThrownBy(() -> service.delete("http://localhost:9000/only-bucket"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid MinIO pathUrl");
        assertThatThrownBy(() -> service.delete(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
