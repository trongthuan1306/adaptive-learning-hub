from typing import List, Literal, Optional

from pydantic import BaseModel, Field


class LearningPathChunk(BaseModel):
    chunkId: int = Field(gt=0)
    chunkIndex: int = Field(ge=0)
    documentId: int = Field(gt=0)
    documentTitle: str
    chunkText: str = Field(min_length=1, max_length=100000)


class LearningPathSkill(BaseModel):
    id: int = Field(gt=0)
    name: str
    description: Optional[str] = None
    assessed: bool
    mastery: float = Field(ge=0, le=100)
    assessmentCount: int = Field(default=0, ge=0)
    incorrectCount: int = Field(default=0, ge=0)


class LearningPathError(BaseModel):
    skillId: Optional[int] = Field(default=None, gt=0)
    skillName: Optional[str] = None
    detail: str


class PreviousLearningPath(BaseModel):
    title: str
    status: str
    completedActivities: int = Field(ge=0)
    totalActivities: int = Field(ge=0)


class LearningPathStrategy(BaseModel):
    objective: str
    teachingGuidance: str
    targetSkillCount: int = Field(ge=1, le=20)
    activityCount: int = Field(ge=1, le=30)
    difficulty: Literal["EASY", "MEDIUM", "HARD"]
    masteryTarget: int = Field(ge=0, le=100)
    reviewRatio: int = Field(ge=0, le=100)
    standardRatio: int = Field(ge=0, le=100)
    challengeRatio: int = Field(ge=0, le=100)
    finalQuizEnabled: bool
    finalQuizQuestionCount: int = Field(ge=0, le=50)
    finalEssayEnabled: bool
    finalEssayQuestionCount: int = Field(ge=0, le=20)


class LearningPathGenerationRequest(BaseModel):
    courseTitle: str
    scopeType: Literal["MODULE", "COURSE"]
    scopeTitle: str
    studentId: int = Field(gt=0)
    studentName: str
    classification: Literal["NEEDS_SUPPORT", "AVERAGE", "ADVANCED"]
    progressPercentage: float = Field(ge=0, le=100)
    strategy: LearningPathStrategy
    skills: List[LearningPathSkill] = Field(min_length=1)
    specificErrors: List[LearningPathError] = Field(default_factory=list)
    previousPaths: List[PreviousLearningPath] = Field(default_factory=list)
    chunks: List[LearningPathChunk] = Field(min_length=1)


class LearningPathTargetSkill(BaseModel):
    skillId: int = Field(gt=0)
    currentMastery: float = Field(ge=0, le=100)
    targetMastery: float = Field(ge=0, le=100)
    reason: str


class LearningPathActivity(BaseModel):
    position: int = Field(ge=1)
    type: Literal["REVIEW", "STANDARD", "CHALLENGE"]
    title: str
    objective: str
    instructions: str
    skillIds: List[int] = Field(min_length=1)
    sourceChunkIds: List[int] = Field(min_length=1)
    completionCriteria: str


class LearningPathFinalQuiz(BaseModel):
    enabled: bool
    questionCount: int = Field(ge=0, le=50)


class LearningPathFinalEssay(BaseModel):
    enabled: bool
    questionCount: int = Field(ge=0, le=20)


class LearningPathFinalAssessment(BaseModel):
    quiz: LearningPathFinalQuiz
    essay: LearningPathFinalEssay


class LearningPathGenerationResponse(BaseModel):
    title: str
    rationale: str
    targetMastery: int = Field(ge=0, le=100)
    targetSkills: List[LearningPathTargetSkill] = Field(min_length=1)
    activities: List[LearningPathActivity] = Field(min_length=1)
    finalAssessment: LearningPathFinalAssessment
