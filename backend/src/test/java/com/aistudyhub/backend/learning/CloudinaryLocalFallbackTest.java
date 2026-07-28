package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.service.CloudinaryStorageService;
import com.aistudyhub.backend.service.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudinaryLocalFallbackTest {

    @Mock FileStorageService fileStorageService;

    @Test
    void missingCloudinaryConfigurationFallsBackToLocalStorage() throws Exception {
        CloudinaryStorageService service =
                new CloudinaryStorageService(fileStorageService);
        ReflectionTestUtils.setField(service, "cloudName", "");
        ReflectionTestUtils.setField(service, "apiKey", "");
        ReflectionTestUtils.setField(service, "apiSecret", "");
        ReflectionTestUtils.setField(service, "fallbackToLocal", true);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "lesson.mp4",
                "video/mp4",
                new byte[]{1, 2, 3}
        );
        when(fileStorageService.saveFile(file)).thenReturn("stored-video.mp4");

        var result = service.upload(file);

        assertThat(result.getStorageProvider()).isEqualTo("LOCAL");
        assertThat(result.getPublicId()).isEqualTo("stored-video.mp4");
        assertThat(result.getSecureUrl()).isNull();
    }
}
