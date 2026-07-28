import json
import unittest
from unittest.mock import patch

from learning_path_service import generate_learning_path
from schemas.learning_path_schema import LearningPathGenerationRequest


class _Response:
    def __init__(self, value, is_json=True):
        self.text = json.dumps(value) if is_json else value


class _Models:
    def __init__(self, responses):
        self.responses = iter(responses)
        self.calls = 0

    def generate_content(self, **_kwargs):
        self.calls += 1
        return next(self.responses)


class _Client:
    def __init__(self, responses):
        self.models = _Models(responses)
        self.closed = False

    def close(self):
        self.closed = True


def _request(classification="NEEDS_SUPPORT", chunk_count=2):
    return LearningPathGenerationRequest(
        courseTitle="Backend",
        scopeType="COURSE",
        scopeTitle="Backend",
        studentId=7,
        studentName="Student",
        classification=classification,
        progressPercentage=60,
        strategy={
            "objective": "Improve",
            "teachingGuidance": "Ground every activity",
            "targetSkillCount": 2,
            "activityCount": 2,
            "difficulty": "HARD" if classification == "ADVANCED" else "EASY",
            "masteryTarget": 80,
            "reviewRatio": 40,
            "standardRatio": 40,
            "challengeRatio": 20,
            "finalQuizEnabled": True,
            "finalQuizQuestionCount": 5,
            "finalEssayEnabled": True,
            "finalEssayQuestionCount": 1,
        },
        skills=[
            {
                "id": 10,
                "name": "REST API",
                "description": "Build REST APIs",
                "assessed": True,
                "mastery": 45,
                "assessmentCount": 2,
                "incorrectCount": 3,
            }
        ],
        specificErrors=[],
        previousPaths=[],
        chunks=[
            {
                "chunkId": 1000 + index,
                "chunkIndex": index,
                "documentId": 20,
                "documentTitle": "API Guide",
                "chunkText": f"Chunk {index} teaches REST API design.",
            }
            for index in range(chunk_count)
        ],
    )


def _path(chunk_ids):
    return {
        "title": "Personal REST API path",
        "rationale": "Targets current evidence",
        "targetMastery": 80,
        "targetSkills": [
            {
                "skillId": 10,
                "currentMastery": 45,
                "targetMastery": 80,
                "reason": "Current mastery is below target",
            }
        ],
        "activities": [
            {
                "position": 1,
                "type": "REVIEW",
                "title": "Review API design",
                "objective": "Explain endpoint design",
                "instructions": "Review and apply the source material",
                "skillIds": [10],
                "sourceChunkIds": chunk_ids,
                "completionCriteria": "Complete the design",
            }
        ],
        "finalAssessment": {
            "quiz": {"enabled": False, "questionCount": 0},
            "essay": {"enabled": False, "questionCount": 0},
        },
    }


class LearningPathServiceTest(unittest.TestCase):
    def test_direct_support_path_is_grounded_and_assessment_is_forced(self):
        client = _Client([_Response(_path([1000]))])
        with patch("learning_path_service._client", return_value=client):
            result = generate_learning_path(_request())

        self.assertEqual(1, client.models.calls)
        self.assertEqual([1000], result.activities[0].sourceChunkIds)
        self.assertTrue(result.finalAssessment.quiz.enabled)
        self.assertEqual(5, result.finalAssessment.quiz.questionCount)
        self.assertTrue(result.finalAssessment.essay.enabled)
        self.assertEqual(1, result.finalAssessment.essay.questionCount)
        self.assertTrue(client.closed)

    def test_advanced_large_scope_summarizes_then_refines_original_chunks(self):
        draft = _path([1000, 1035])
        refined = _path([1000, 1035])
        client = _Client([
            _Response("Summary with CHUNK_ID 1000", is_json=False),
            _Response("Summary with CHUNK_ID 1035", is_json=False),
            _Response(draft),
            _Response(refined),
        ])
        with patch("learning_path_service._client", return_value=client):
            result = generate_learning_path(_request("ADVANCED", 41))

        self.assertEqual(4, client.models.calls)
        self.assertEqual([1000, 1035], result.activities[0].sourceChunkIds)
        self.assertTrue(client.closed)

    def test_invalid_chunk_evidence_is_rejected(self):
        client = _Client([_Response(_path([999999]))])
        with patch("learning_path_service._client", return_value=client):
            with self.assertRaises(Exception):
                generate_learning_path(_request())


if __name__ == "__main__":
    unittest.main()
