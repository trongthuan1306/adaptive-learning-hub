package com.aistudyhub.backend.dto.response;

public record ClassDashboardSummaryResponse(
        long essaysProcessing,
        long essaysWaitingForReview,
        long essaysReadyToRelease,
        long promptInjectionSubmissions,
        long completedPathsWithoutNext
) {}
