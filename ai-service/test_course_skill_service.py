import json
import unittest
from unittest.mock import patch

from schemas.course_skill_schema import CourseSkillExtractionRequest
from course_skill_service import extract_course_skills


class _Response:
    def __init__(self, skills):
        self.text = json.dumps({"skills": skills})


class _Models:
    def __init__(self, responses):
        self._responses = iter(responses)
        self.calls = 0

    def generate_content(self, **_kwargs):
        self.calls += 1
        return next(self._responses)


class _Client:
    def __init__(self, responses):
        self.models = _Models(responses)
        self.closed = False

    def close(self):
        self.closed = True


def _request(chunk_count):
    return CourseSkillExtractionRequest(
        courseTitle="English",
        moduleTitle="Grammar",
        lessonTitle="Tenses",
        existingSkills=[
            {
                "id": 11,
                "name": "Sentence construction",
                "description": "Build grammatically correct sentences",
            }
        ],
        totalChunks=chunk_count,
        chunks=[
            {
                "chunkId": 1000 + index,
                "chunkIndex": index,
                "chunkText": f"Material chunk {index}",
                "textLength": 20,
            }
            for index in range(chunk_count)
        ],
    )


class CourseSkillServiceTest(unittest.TestCase):
    def test_uses_one_call_for_up_to_40_chunks(self):
        client = _Client([
            _Response([
                {
                    "name": "Verb tense usage",
                    "description": "Use verb tenses correctly",
                    "confidence": 0.9,
                    "matchType": "NEW",
                    "existingSkillId": None,
                    "evidenceChunkIds": [1000],
                }
            ])
        ])
        with patch("course_skill_service._client", return_value=client):
            result = extract_course_skills(_request(40))

        self.assertEqual(1, client.models.calls)
        self.assertEqual("Verb tense usage", result.skills[0].name)
        self.assertTrue(client.closed)

    def test_map_reduces_more_than_40_chunks(self):
        client = _Client([
            _Response([
                {
                    "name": "Verb tense usage",
                    "description": "Use verb tenses correctly",
                    "confidence": 0.8,
                    "matchType": "NEW",
                    "existingSkillId": None,
                    "evidenceChunkIds": [1000],
                }
            ]),
            _Response([
                {
                    "name": "Article usage",
                    "description": "Use English articles correctly",
                    "confidence": 0.85,
                    "matchType": "NEW",
                    "existingSkillId": None,
                    "evidenceChunkIds": [1035],
                }
            ]),
            _Response([
                {
                    "name": "Grammar accuracy",
                    "description": "Apply core grammar accurately",
                    "confidence": 0.9,
                    "matchType": "NEW",
                    "existingSkillId": None,
                    "evidenceChunkIds": [1000, 1035],
                }
            ]),
        ])
        with patch("course_skill_service._client", return_value=client):
            result = extract_course_skills(_request(41))

        self.assertEqual(3, client.models.calls)
        self.assertEqual(["Grammar accuracy"], [skill.name for skill in result.skills])
        self.assertEqual([1000, 1035], result.skills[0].evidenceChunkIds)
        self.assertTrue(client.closed)

    def test_preserves_existing_skill_match(self):
        client = _Client([
            _Response([
                {
                    "name": "Sentence construction",
                    "description": "Build grammatically correct sentences",
                    "confidence": 0.95,
                    "matchType": "EXISTING",
                    "existingSkillId": 11,
                    "evidenceChunkIds": [1000],
                }
            ])
        ])
        with patch("course_skill_service._client", return_value=client):
            result = extract_course_skills(_request(1))

        self.assertEqual("EXISTING", result.skills[0].matchType)
        self.assertEqual(11, result.skills[0].existingSkillId)

    def test_discards_evidence_chunk_ids_that_were_not_sent(self):
        client = _Client([
            _Response([
                {
                    "name": "Invented evidence",
                    "description": "Should not be persisted",
                    "confidence": 0.9,
                    "matchType": "NEW",
                    "existingSkillId": None,
                    "evidenceChunkIds": [999999],
                }
            ])
        ])
        with patch("course_skill_service._client", return_value=client):
            result = extract_course_skills(_request(1))

        self.assertEqual([], result.skills)


if __name__ == "__main__":
    unittest.main()
