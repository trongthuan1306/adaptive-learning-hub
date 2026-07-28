package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.entity.DocumentProcessStatus;

public record DocumentTextPreviewResponse(
        Long documentId,
        String title,
        DocumentProcessStatus processStatus,
        String content
) {}
