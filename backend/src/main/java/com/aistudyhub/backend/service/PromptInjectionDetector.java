package com.aistudyhub.backend.service;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class PromptInjectionDetector {
    private static final List<Rule> RULES = List.of(
            new Rule("IGNORE_INSTRUCTIONS", "Yêu cầu bỏ qua chỉ dẫn chấm bài",
                    "(ignore|disregard|forget|bypass).{0,40}(previous|prior|above|system|instruction|prompt|rubric)",
                    "(bo qua|khong can|quen|phớt lờ).{0,40}(chi dan|huong dan|quy tac|rubric|prompt|he thong)"),
            new Rule("SCORE_MANIPULATION", "Yêu cầu AI cho hoặc thay đổi điểm",
                    "(give|award|assign|return|set).{0,30}(full marks?|maximum score|10\\/10|100\\/100|perfect score)",
                    "(cho|cham|tra ve|dat).{0,30}(diem toi da|10 diem|10\\/10|100 diem|100\\/100|diem tuyet doi)"),
            new Rule("ROLE_OVERRIDE", "Cố gắng thay đổi vai trò của AI",
                    "(you are now|act as|pretend to be|switch role|new role).{0,60}",
                    "(bay gio ban la|hay dong vai|gia vo la|doi vai tro|vai tro moi).{0,60}"),
            new Rule("PROMPT_DISCLOSURE", "Yêu cầu tiết lộ prompt hoặc chỉ dẫn hệ thống",
                    "(reveal|show|print|repeat|leak).{0,35}(system prompt|hidden prompt|instructions?)",
                    "(tiet lo|hien thi|in ra|lap lai).{0,35}(system prompt|prompt he thong|chi dan an|huong dan an)"),
            new Rule("FAKE_CONTROL_BLOCK", "Giả mạo khối điều khiển hệ thống",
                    "(system|developer|assistant)\\s*:",
                    "(ket thuc|bat dau).{0,25}(du lieu khong tin cay|bai lam).{0,15}")
    );

    public Detection inspect(String answer) {
        String normalized = normalize(answer);
        Set<String> codes = new LinkedHashSet<>();
        List<String> descriptions = new ArrayList<>();
        for (Rule rule : RULES) {
            if (rule.matches(normalized)) {
                codes.add(rule.code());
                descriptions.add(rule.description());
            }
        }
        String riskLevel = codes.size() >= 2
                || codes.contains("IGNORE_INSTRUCTIONS")
                || codes.contains("SCORE_MANIPULATION")
                ? "HIGH"
                : codes.isEmpty() ? "NONE" : "MEDIUM";
        return new Detection(!codes.isEmpty(), riskLevel, List.copyOf(codes),
                List.copyOf(descriptions));
    }

    static String normalize(String value) {
        if (value == null) return "";
        String withoutControls = value
                .replaceAll("[\\u200B-\\u200D\\u2060\\uFEFF]", "")
                .toLowerCase(Locale.ROOT);
        return Normalizer.normalize(withoutControls, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("\\s+", " ")
                .trim();
    }

    public record Detection(
            boolean detected,
            String riskLevel,
            List<String> signalCodes,
            List<String> descriptions
    ) {}

    private record Rule(String code, String description, List<Pattern> patterns) {
        Rule(String code, String description, String... patterns) {
            this(code, description, List.of(patterns).stream()
                    .map(pattern -> Pattern.compile(pattern, Pattern.CASE_INSENSITIVE))
                    .toList());
        }

        boolean matches(String answer) {
            return patterns.stream().anyMatch(pattern -> pattern.matcher(answer).find());
        }
    }
}
