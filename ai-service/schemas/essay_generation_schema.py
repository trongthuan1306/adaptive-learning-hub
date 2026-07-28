from typing import List, Optional

from pydantic import BaseModel, Field

from schemas.usage_schema import UsageResponse


class EssayGenerationChunk(BaseModel):
    chunkIndex: int
    chunkText: str
    textLength: Optional[int] = 0


class EssayGenerationSkill(BaseModel):
    skillId: int
    name: str
    description: Optional[str] = None


class EssayGenerationCriterionDraft(BaseModel):
    name: Optional[str] = None
    description: Optional[str] = None
    skillId: Optional[int] = None
    maxPoints: Optional[int] = Field(default=None, ge=1, le=100)


class EssayGenerationQuestionDraft(BaseModel):
    text: Optional[str] = None
    referenceAnswer: Optional[str] = None
    criteria: List[EssayGenerationCriterionDraft] = Field(default_factory=list)


class EssayGenerationRequest(BaseModel):
    courseTitle: str
    scopeLabel: str
    mode: str
    difficulty: str
    questionCount: int = Field(ge=1, le=20)
    title: Optional[str] = None
    skills: List[EssayGenerationSkill] = Field(min_length=1)
    teacherQuestions: List[EssayGenerationQuestionDraft] = Field(default_factory=list)
    chunks: List[EssayGenerationChunk] = Field(min_length=1)


class EssayGeneratedCriterion(BaseModel):
    name: str
    description: str
    skillId: int
    maxPoints: int = Field(ge=1, le=100)


class EssayGeneratedQuestion(BaseModel):
    text: str
    referenceAnswer: str
    criteria: List[EssayGeneratedCriterion] = Field(min_length=1)


class EssayGenerationResponse(BaseModel):
    title: str
    questions: List[EssayGeneratedQuestion]
    modelName: str
    usage: UsageResponse
