from typing import List, Optional

from pydantic import BaseModel, Field


class EssayCriterionRequest(BaseModel):
    criterionId: int
    name: str
    description: str
    skillName: str
    maxPoints: float = Field(gt=0)


class EssayQuestionRequest(BaseModel):
    questionId: int
    question: str
    referenceAnswer: str
    studentAnswer: str
    promptInjectionDetected: bool = False
    promptInjectionRiskLevel: str = "NONE"
    promptInjectionSignals: List[str] = Field(default_factory=list)
    criteria: List[EssayCriterionRequest]


class EssayGradingRequest(BaseModel):
    essayTitle: str
    questions: List[EssayQuestionRequest] = Field(min_length=1)


class EssayCriterionGrade(BaseModel):
    criterionId: int
    score: float
    reason: str
    evidence: Optional[str] = None
    improvement: Optional[str] = None
    confidence: float = Field(ge=0, le=1)


class EssayQuestionGrade(BaseModel):
    questionId: int
    overallFeedback: str
    confidence: float = Field(ge=0, le=1)
    criteria: List[EssayCriterionGrade]


class EssayGradingResponse(BaseModel):
    overallFeedback: str
    confidence: float = Field(ge=0, le=1)
    modelName: str
    questionGradings: List[EssayQuestionGrade]
