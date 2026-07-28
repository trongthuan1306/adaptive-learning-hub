import json
import logging
import re
from typing import List

from fastapi import HTTPException
from google.genai import types

from settings import GEMINI_API_KEY, GEMINI_MODEL
from schemas.course_skill_schema import (
    CourseSkillChunk,
    CourseSkillExtractionRequest,
    CourseSkillExtractionResponse,
    SuggestedSkill,
)

logger = logging.getLogger("ai-service.course-skills")

DIRECT_CHUNK_LIMIT = 40
MAP_GROUP_SIZE = 35


def _client():
    from google import genai
    if not GEMINI_API_KEY:
        raise HTTPException(status_code=503, detail="GEMINI_API_KEY is not set")
    return genai.Client(api_key=GEMINI_API_KEY)


def _parse_json(text: str) -> dict:
    cleaned = (text or "").replace("```json", "").replace("```", "").strip()
    match = re.search(r"\{.*\}", cleaned, re.DOTALL)
    if not match:
        raise HTTPException(status_code=502, detail="Gemini returned invalid skill JSON")
    try:
        return json.loads(match.group(0))
    except json.JSONDecodeError as error:
        raise HTTPException(
            status_code=502,
            detail=f"Gemini returned invalid skill JSON: {error}",
        )


def _existing_skill_text(request: CourseSkillExtractionRequest) -> str:
    if not request.existingSkills:
        return "[]"
    return json.dumps(
        [
            {
                "id": skill.id,
                "name": skill.name,
                "description": skill.description,
            }
            for skill in request.existingSkills
        ],
        ensure_ascii=False,
    )


def _build_extraction_prompt(
    request: CourseSkillExtractionRequest,
    material: str,
    part_label: str | None = None,
) -> str:
    part_context = (
        f"\nThis material is {part_label}. Extract only skills supported by this part.\n"
        if part_label
        else ""
    )
    return f"""
You extract assessable course skills from learning material.

Course: {request.courseTitle}
Module: {request.moduleTitle}
Lesson: {request.lessonTitle}
{part_context}
Existing official skills (JSON):
{_existing_skill_text(request)}

Rules:
- Return 3 to 10 concise, assessable skills actually taught by the material.
- A skill must describe knowledge or ability that can be tested in a quiz.
- Do not return broad labels such as "Introduction" or "Conclusion".
- Do not suppress a taught skill merely because it already exists.
- If a taught skill matches or paraphrases an existing official skill, use the
  official skill's exact id and name, set matchType to "EXISTING", and set
  existingSkillId to that id.
- Otherwise set matchType to "NEW" and existingSkillId to null.
- evidenceChunkIds must contain one or more CHUNK_ID values from the material
  that directly support the skill.
- Never invent a chunk id and never use CHUNK_INDEX as evidenceChunkIds.
- Keep each name under 100 characters.
- Confidence must be between 0 and 1.
- Return JSON only with this shape:
{{
  "skills": [
    {{
      "name": "Skill name",
      "description": "What the learner should understand or be able to do",
      "confidence": 0.9,
      "matchType": "EXISTING or NEW",
      "existingSkillId": 123,
      "evidenceChunkIds": [1001, 1002]
    }}
  ]
}}

Material:
{material}
"""


def _build_reduce_prompt(
    request: CourseSkillExtractionRequest,
    candidates: List[SuggestedSkill],
) -> str:
    candidate_json = json.dumps(
        [
            {
                "name": skill.name,
                "description": skill.description,
                "confidence": skill.confidence,
                "matchType": skill.matchType,
                "existingSkillId": skill.existingSkillId,
                "evidenceChunkIds": skill.evidenceChunkIds,
            }
            for skill in candidates
        ],
        ensure_ascii=False,
    )
    return f"""
You consolidate course-skill candidates extracted from different parts of one
learning document.

Course: {request.courseTitle}
Module: {request.moduleTitle}
Lesson: {request.lessonTitle}

Existing official skills (JSON):
{_existing_skill_text(request)}

Rules:
- Merge duplicate, synonymous, overlapping, or paraphrased candidates.
- Preserve an EXISTING match when the document actually teaches that official
  skill; never convert it into NEW.
- Never merge candidates that reference different existingSkillId values.
- For EXISTING use the official skill's exact id and name.
- For NEW set existingSkillId to null.
- Preserve and merge evidenceChunkIds from the candidates that support the
  consolidated skill.
- evidenceChunkIds may only contain ids present in the candidates. Never invent
  an id.
- Keep only assessable skills that are meaningfully taught by the document.
- Prefer stable course-level abilities over tiny headings or isolated terms.
- Return at most 10 skills.
- Keep each name under 100 characters.
- Confidence must be between 0 and 1.
- Return JSON only with this shape:
{{
  "skills": [
    {{
      "name": "Skill name",
      "description": "What the learner should understand or be able to do",
      "confidence": 0.9,
      "matchType": "EXISTING or NEW",
      "existingSkillId": 123,
      "evidenceChunkIds": [1001, 1002]
    }}
  ]
}}

Candidates from all document parts:
{candidate_json}
"""


def _generate_skills(
    client,
    prompt: str,
    allowed_chunk_ids: set[int],
) -> List[SuggestedSkill]:
    response = client.models.generate_content(
        model=GEMINI_MODEL,
        contents=prompt,
        config=types.GenerateContentConfig(
            temperature=0.2,
            response_mime_type="application/json",
        ),
    )
    parsed = _parse_json(response.text)
    skills = CourseSkillExtractionResponse.model_validate(parsed).skills
    sanitized = []
    for skill in skills:
        evidence_ids = [
            chunk_id for chunk_id in skill.evidenceChunkIds
            if chunk_id in allowed_chunk_ids
        ]
        if not evidence_ids:
            logger.warning(
                "Discarding skill '%s' because Gemini returned no valid evidence chunk",
                skill.name,
            )
            continue
        sanitized.append(skill.model_copy(
            update={"evidenceChunkIds": list(dict.fromkeys(evidence_ids))}
        ))
    return sanitized


def _deduplicate(skills: List[SuggestedSkill]) -> List[SuggestedSkill]:
    deduplicated = {}
    for skill in skills:
        key = (
            f"existing:{skill.existingSkillId}"
            if skill.matchType == "EXISTING" and skill.existingSkillId
            else "new:" + " ".join(skill.name.lower().split())
        )
        if not key:
            continue
        current = deduplicated.get(key)
        if current is None:
            deduplicated[key] = skill
            continue
        evidence_ids = list(dict.fromkeys(
            current.evidenceChunkIds + skill.evidenceChunkIds
        ))
        preferred = skill if skill.confidence > current.confidence else current
        deduplicated[key] = preferred.model_copy(
            update={"evidenceChunkIds": evidence_ids}
        )
    return list(deduplicated.values())


def _material(chunks: List[CourseSkillChunk]) -> str:
    return "\n\n".join(
        f"[CHUNK_ID: {chunk.chunkId} | CHUNK_INDEX: {chunk.chunkIndex}]\n"
        f"{chunk.chunkText}"
        for chunk in chunks
    )


def _valid_chunks(request: CourseSkillExtractionRequest) -> List[CourseSkillChunk]:
    chunks = [
        chunk for chunk in request.chunks
        if chunk.chunkText and str(chunk.chunkText).strip()
    ]
    if not chunks:
        raise HTTPException(
            status_code=400,
            detail="No valid chunks with text were provided for skill extraction",
        )
    chunks.sort(key=lambda chunk: chunk.chunkIndex)
    return chunks


def extract_course_skills(
    request: CourseSkillExtractionRequest,
) -> CourseSkillExtractionResponse:
    valid_chunks = _valid_chunks(request)
    logger.info(
        "Processing course-skill extraction: course=%s module=%s lesson=%s "
        "validChunks=%s totalChunks=%s",
        request.courseTitle,
        request.moduleTitle,
        request.lessonTitle,
        len(valid_chunks),
        request.totalChunks,
    )
    client = None
    try:
        # Keep a strong reference to the client for the entire request. Calling
        # `_client().models.generate_content(...)` directly can allow the
        # temporary Client object to be finalized while the Models request is
        # still using its underlying HTTP transport.
        client = _client()
        if len(valid_chunks) <= DIRECT_CHUNK_LIMIT:
            logger.info(
                "[DIRECT COURSE SKILLS] Processing %s chunks in one Gemini call",
                len(valid_chunks),
            )
            material = _material(valid_chunks)
            skills = _generate_skills(
                client,
                _build_extraction_prompt(request, material),
                {chunk.chunkId for chunk in valid_chunks},
            )
            return CourseSkillExtractionResponse(
                skills=_deduplicate(skills)[:10]
            )

        groups = [
            valid_chunks[index:index + MAP_GROUP_SIZE]
            for index in range(0, len(valid_chunks), MAP_GROUP_SIZE)
        ]
        logger.info(
            "[MAP REDUCE COURSE SKILLS] Processing %s chunks in %s groups",
            len(valid_chunks),
            len(groups),
        )
        candidates: List[SuggestedSkill] = []
        for index, group in enumerate(groups):
            logger.info(
                "[MAP COURSE SKILLS] Processing group %s/%s with %s chunks",
                index + 1,
                len(groups),
                len(group),
            )
            material = _material(group)
            candidates.extend(_generate_skills(
                client,
                _build_extraction_prompt(
                    request,
                    material,
                    f"part {index + 1} of {len(groups)}",
                ),
                {chunk.chunkId for chunk in group},
            ))

        candidates = _deduplicate(candidates)
        if not candidates:
            return CourseSkillExtractionResponse(skills=[])
        logger.info(
            "[REDUCE COURSE SKILLS] Consolidating %s candidates",
            len(candidates),
        )
        final_skills = _generate_skills(
            client,
            _build_reduce_prompt(request, candidates),
            {chunk.chunkId for chunk in valid_chunks},
        )
        return CourseSkillExtractionResponse(
            skills=_deduplicate(final_skills)[:10]
        )
    except HTTPException:
        raise
    except Exception as error:
        logger.exception("Gemini course-skill extraction failed")
        raise HTTPException(status_code=502, detail=str(error))
    finally:
        if client is not None:
            try:
                client.close()
            except Exception:
                logger.warning("Failed to close Gemini course-skill client")
