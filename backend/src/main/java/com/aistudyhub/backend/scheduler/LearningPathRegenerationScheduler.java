package com.aistudyhub.backend.scheduler;

import com.aistudyhub.backend.service.LearningPathService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class LearningPathRegenerationScheduler {

    private final LearningPathService learningPathService;

    @Scheduled(
            fixedDelayString =
                    "${learning-path.regeneration-delay-ms:300000}"
    )
    public void generateDueDrafts() {
        for (Long pathId : learningPathService.dueForRegeneration()) {
            try {
                learningPathService.regenerateOne(pathId);
            } catch (Exception error) {
                log.error(
                        "Automatic learning-path regeneration failed for pathId={}",
                        pathId,
                        error
                );
                learningPathService.recordRegenerationFailure(
                        pathId,
                        error.getMessage()
                );
            }
        }
    }
}
