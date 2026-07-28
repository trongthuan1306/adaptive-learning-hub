import json
import logging
import re
from typing import List

from fastapi import HTTPException
from google.genai import types

from schemas.learning_path_schema import (
    LearningPathActivity,
    LearningPathChunk,
    LearningPathFinalAssessment,
    LearningPathFinalEssay,
    LearningPathFinalQuiz,
    LearningPathGenerationRequest,
    LearningPathGenerationResponse,
)
from settings import GEMINI_API_KEY, GEMINI_MODEL

logger = logging.getLogger("ai-service.learning-path")

DIRECT_CHUNK_LIMIT = 40
SUMMARY_GROUP_SIZE = 35


def _client():
    from google import genai
    if not GEMINI_API_KEY:
        raise HTTPException(status_code=503, detail="GEMINI_API_KEY is not set")
    return genai.Client(api_key=GEMINI_API_KEY)


def _parse_json(text: str) -> dict:
    cleaned = (text or "").replace("```json", "").replace("```", "").strip()
    match = re.search(r"\{.*\}", cleaned, re.DOTALL)
    if not match:
        raise HTTPException(
            status_code=502,
            detail="Gemini returned invalid learning-path JSON",
        )
    try:
        return json.loads(match.group(0))
    except json.JSONDecodeError as error:
        raise HTTPException(
            status_code=502,
            detail=f"Gemini returned invalid learning-path JSON: {error}",
        )


def _generate_json(client, prompt: str) -> LearningPathGenerationResponse:
    response = client.models.generate_content(
        model=GEMINI_MODEL,
        contents=prompt,
        config=types.GenerateContentConfig(
            temperature=0.25,
            response_mime_type="application/json",
        ),
    )
    return LearningPathGenerationResponse.model_validate(
        _parse_json(response.text)
    )


def _generate_text(client, prompt: str) -> str:
    response = client.models.generate_content(
        model=GEMINI_MODEL,
        contents=prompt,
        config=types.GenerateContentConfig(temperature=0.2),
    )
    text = (response.text or "").strip()
    if not text:
        raise HTTPException(
            status_code=502,
            detail="Gemini returned an empty learning-material summary",
        )
    return text


def _chunk_material(chunks: List[LearningPathChunk]) -> str:
    return "\n\n".join(
        (
            f"[CHUNK_ID: {chunk.chunkId} | DOCUMENT: {chunk.documentTitle} "
            f"| INDEX: {chunk.chunkIndex}]\n{chunk.chunkText}"
        )
        for chunk in chunks
    )


def _student_context(request: LearningPathGenerationRequest) -> str:
    return json.dumps(
        {
            "studentId": request.studentId,
            "studentName": request.studentName,
            "classification": request.classification,
            "progressPercentage": request.progressPercentage,
            "skills": [skill.model_dump() for skill in request.skills],
            "specificErrors": [
                error.model_dump() for error in request.specificErrors
            ],
            "previousPaths": [
                path.model_dump() for path in request.previousPaths
            ],
        },
        ensure_ascii=False,
    )


def _strategy_context(request: LearningPathGenerationRequest) -> str:
    return json.dumps(request.strategy.model_dump(), ensure_ascii=False)


def _group_instruction(request: LearningPathGenerationRequest) -> str:
    if request.classification == "NEEDS_SUPPORT":
        return """
The learner is in NEEDS_SUPPORT.
- Prioritize the lowest-mastery skills and the learner's concrete errors.
- Break content into short, explicit steps.
- Explain foundations before practice and increase difficulty gradually.
- Prefer REVIEW, then STANDARD. Keep CHALLENGE limited and achievable.
- If a previous path was incomplete, reduce task size and cognitive load.
"""
    if request.classification == "AVERAGE":
        return """
The learner is in AVERAGE.
- Strengthen skills that are close to the mastery target but still unstable.
- Combine selective review with application and eligible next-scope skills.
- Do not reteach already-mastered content unnecessarily.
- Include at least one meaningful breakthrough activity.
- Increase difficulty gradually from STANDARD to CHALLENGE.
"""
    return """
The learner is in ADVANCED.
- Analyze the whole selected module/course, not only weak skills.
- Combine multiple mastered skills into deep, authentic challenges.
- Minimize repetition and recall-only tasks.
- Prefer synthesis, evaluation, optimization, open problems, or a mini project.
- If all scope content is complete, produce a capstone rather than fake remediation.
"""


def _output_contract(request: LearningPathGenerationRequest) -> str:
    return f"""
Return JSON only:
{{
  "title": "Personal path title",
  "rationale": "Why this path fits this learner",
  "targetMastery": {request.strategy.masteryTarget},
  "targetSkills": [
    {{
      "skillId": 1,
      "currentMastery": 50,
      "targetMastery": {request.strategy.masteryTarget},
      "reason": "Why this skill is targeted"
    }}
  ],
  "activities": [
    {{
      "position": 1,
      "type": "REVIEW or STANDARD or CHALLENGE",
      "title": "Activity title",
      "objective": "Measurable objective",
      "instructions": "LÝ THUYẾT\\nExplain only facts supported by the cited source chunks.\\n\\nVÍ DỤ MINH HỌA\\nGive a concrete example found in or directly derived from those chunks.",
      "skillIds": [1],
      "sourceChunkIds": [1001],
      "completionCriteria": "Observable completion condition"
    }}
  ],
  "finalAssessment": {{
    "quiz": {{
      "enabled": {str(request.strategy.finalQuizEnabled).lower()},
      "questionCount": {request.strategy.finalQuizQuestionCount}
    }},
    "essay": {{
      "enabled": {str(request.strategy.finalEssayEnabled).lower()},
      "questionCount": {request.strategy.finalEssayQuestionCount}
    }}
  }}
}}
"""


def _path_prompt(
    request: LearningPathGenerationRequest,
    material: str,
    material_is_summary: bool = False,
    draft: LearningPathGenerationResponse | None = None,
) -> str:
    draft_context = ""
    if draft is not None:
        draft_context = f"""
An initial path was selected from summaries:
{draft.model_dump_json()}

Refine it using the original source chunks below. Keep only supported skills
and chunk ids. Make instructions concrete and grounded.
"""
    material_note = (
        "The material contains temporary summaries. Every cited CHUNK_ID must "
        "come from those summaries. Select topics and evidence conservatively."
        if material_is_summary
        else "The material contains original document chunks."
    )
    return f"""
You design a personalized learning path inside an LMS.

Course: {request.courseTitle}
Scope: {request.scopeType} - {request.scopeTitle}

Student evidence (JSON):
{_student_context(request)}

Teacher strategy (JSON):
{_strategy_context(request)}

Teacher configuration is mandatory. Use approximately the requested REVIEW,
STANDARD, and CHALLENGE ratios across content volume. Generate exactly
{request.strategy.activityCount} activities when the evidence supports it.
The mastery target is a design goal only; never claim that completing the path
automatically changes mastery.

{_group_instruction(request)}

Rules:
- Use only the supplied learning material.
- Never invent a skill id or chunk id.
- Every activity must cite at least one supplied skillId and sourceChunkId.
- Every activity is a mini lesson, not merely an assignment. Its instructions
  must first teach and explain the relevant concept in clear detail, then give
  at least one concrete example grounded in the supplied material.
- The instructions must use exactly these section headings, each on its own
  line: "LÝ THUYẾT" and "VÍ DỤ MINH HỌA". Do not add a practice or exercise
  section. Separate sections
  and paragraphs with blank lines so the LMS can render them clearly.
- Every factual statement and example must be explicitly supported by the
  activity's cited source chunks. If the chunks do not contain enough theory
  or an example, choose different chunks or state only what they contain.
  Never fill missing material from general model knowledge.
- Write enough instructional content for the learner to understand the topic
  without opening the source document. Never make an activity consist only of
  questions, commands, or a reference such as "read CHUNK".
- Adapt explanation depth and scaffolding to the learner classification.
- Select no more than {request.strategy.targetSkillCount} target skills.
- Keep final assessment enabled flags and question counts exactly as configured.
- Do not generate database ids.
- Do not mention prompts, chunks, Gemini, map-reduce, or AI to the learner.

{material_note}
{draft_context}
{_output_contract(request)}

Learning material:
{material}
"""


def _summary_prompt(
    request: LearningPathGenerationRequest,
    group: List[LearningPathChunk],
    index: int,
    total: int,
) -> str:
    return f"""
Summarize part {index} of {total} of the learning material for advanced
personalized-path planning.

Preserve every important topic, assessable ability, prerequisite, advanced
connection, example type, and challenge opportunity. For every item, include
the exact supporting CHUNK_ID values shown in the material. Never invent ids.
Do not create the learning path yet.

Course: {request.courseTitle}
Scope: {request.scopeTitle}

Material:
{_chunk_material(group)}
"""


def _sanitize(
    request: LearningPathGenerationRequest,
    result: LearningPathGenerationResponse,
    allowed_chunk_ids: set[int] | None = None,
) -> LearningPathGenerationResponse:
    allowed_skill_ids = {skill.id for skill in request.skills}
    if allowed_chunk_ids is None:
        allowed_chunk_ids = {chunk.chunkId for chunk in request.chunks}
    target_skills = [
        target for target in result.targetSkills
        if target.skillId in allowed_skill_ids
    ][:request.strategy.targetSkillCount]
    activities = []
    for activity in result.activities:
        skill_ids = list(dict.fromkeys(
            skill_id for skill_id in activity.skillIds
            if skill_id in allowed_skill_ids
        ))
        chunk_ids = list(dict.fromkeys(
            chunk_id for chunk_id in activity.sourceChunkIds
            if chunk_id in allowed_chunk_ids
        ))
        if not skill_ids or not chunk_ids:
            logger.warning(
                "Discarding learning-path activity '%s' with invalid evidence",
                activity.title,
            )
            continue
        activities.append(activity.model_copy(update={
            "position": len(activities) + 1,
            "skillIds": skill_ids,
            "sourceChunkIds": chunk_ids,
        }))
        if len(activities) >= request.strategy.activityCount:
            break
    if not target_skills or not activities:
        raise HTTPException(
            status_code=502,
            detail="Gemini returned no valid grounded learning-path content",
        )
    final_assessment = LearningPathFinalAssessment(
        quiz=LearningPathFinalQuiz(
            enabled=request.strategy.finalQuizEnabled,
            questionCount=(
                request.strategy.finalQuizQuestionCount
                if request.strategy.finalQuizEnabled else 0
            ),
        ),
        essay=LearningPathFinalEssay(
            enabled=request.strategy.finalEssayEnabled,
            questionCount=(
                request.strategy.finalEssayQuestionCount
                if request.strategy.finalEssayEnabled else 0
            ),
        ),
    )
    return result.model_copy(update={
        "targetMastery": request.strategy.masteryTarget,
        "targetSkills": target_skills,
        "activities": activities,
        "finalAssessment": final_assessment,
    })


def generate_learning_path(
    request: LearningPathGenerationRequest,
) -> LearningPathGenerationResponse:
    chunks = sorted(
        request.chunks,
        key=lambda item: (item.documentId, item.chunkIndex, item.chunkId),
    )
    client = None
    try:
        client = _client()
        if len(chunks) <= DIRECT_CHUNK_LIMIT:
            logger.info(
                "[DIRECT LEARNING PATH] group=%s chunks=%s",
                request.classification,
                len(chunks),
            )
            result = _generate_json(
                client,
                _path_prompt(request, _chunk_material(chunks)),
            )
            return _sanitize(request, result)

        groups = [
            chunks[index:index + SUMMARY_GROUP_SIZE]
            for index in range(0, len(chunks), SUMMARY_GROUP_SIZE)
        ]
        logger.info(
            "[SUMMARIZED LEARNING PATH] group=%s chunks=%s groups=%s",
            request.classification,
            len(chunks),
            len(groups),
        )
        summaries = [
            _generate_text(
                client,
                _summary_prompt(request, group, index + 1, len(groups)),
            )
            for index, group in enumerate(groups)
        ]
        summary_material = "\n\n---\n\n".join(
            f"SUMMARY PART {index + 1}:\n{summary}"
            for index, summary in enumerate(summaries)
        )
        draft = _sanitize(
            request,
            _generate_json(
                client,
                _path_prompt(
                    request,
                    summary_material,
                    material_is_summary=True,
                ),
            ),
        )
        selected_ids = {
            chunk_id
            for activity in draft.activities
            for chunk_id in activity.sourceChunkIds
        }
        selected_chunks = [
            chunk for chunk in chunks if chunk.chunkId in selected_ids
        ][:DIRECT_CHUNK_LIMIT]
        if not selected_chunks:
            raise HTTPException(
                status_code=502,
                detail="Gemini summaries selected no valid source chunks",
            )
        refined = _generate_json(
            client,
            _path_prompt(
                request,
                _chunk_material(selected_chunks),
                draft=draft,
            ),
        )
        return _sanitize(
            request,
            refined,
            {chunk.chunkId for chunk in selected_chunks},
        )
    except HTTPException:
        raise
    except Exception as error:
        logger.exception("Gemini learning-path generation failed")
        raise HTTPException(status_code=502, detail=str(error))
    finally:
        if client is not None:
            try:
                client.close()
            except Exception:
                logger.warning("Failed to close Gemini learning-path client")
