package com.aistudyhub.backend.scheduler;

import com.aistudyhub.backend.dto.python.EssayAiDtos.*;
import com.aistudyhub.backend.service.EssayGradingQueueProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

@Component
@Slf4j
public class EssayGradingQueueWorker {
    private final EssayGradingQueueProcessor processor;
    private final RestTemplate restTemplate;

    @Value("${ai.service.base-url}")
    private String aiServiceBaseUrl;

    public EssayGradingQueueWorker(EssayGradingQueueProcessor processor) {
        this.processor = processor;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(180_000);
        this.restTemplate = new RestTemplate(factory);
    }

    @Scheduled(
            fixedDelayString = "${essay.ai.queue.poll-ms:2000}",
            initialDelayString = "${essay.ai.queue.initial-delay-ms:5000}"
    )
    public void processNext() {
        Optional<Long> claimed = processor.claimNext();
        if (claimed.isEmpty()) return;
        Long attemptId = claimed.get();
        try {
            GradeRequest request = processor.buildRequest(attemptId);
            log.info(
                    "Sending complete essay submission {} with {} questions to AI",
                    attemptId,
                    request.questions().size()
            );
            GradeResponse response = restTemplate.postForObject(
                    aiServiceBaseUrl + "/grade-essay",
                    request,
                    GradeResponse.class
            );
            processor.saveSuccess(attemptId, response);
            log.info("AI grading completed for essay submission {}", attemptId);
        } catch (Exception error) {
            log.error(
                    "AI grading failed for essay submission {}",
                    attemptId,
                    error
            );
            try {
                processor.markFailure(attemptId, rootMessage(error));
            } catch (Exception stateError) {
                log.error(
                        "Unable to update failed essay submission {}",
                        attemptId,
                        stateError
                );
            }
        }
    }

    @Scheduled(fixedDelayString = "${essay.ai.queue.recovery-ms:60000}")
    public void recoverInterruptedJobs() {
        processor.recoverStaleJobs(LocalDateTime.now().minusMinutes(10));
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null
                ? current.getClass().getSimpleName()
                : current.getMessage();
    }
}
