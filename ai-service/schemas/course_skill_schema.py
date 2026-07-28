from pydantic import BaseModel, Field, model_validator
from typing import List, Literal, Optional


class CourseSkillChunk(BaseModel):
    chunkId: int = Field(gt=0)
    chunkIndex: int = Field(ge=0)
    chunkText: str = Field(min_length=1, max_length=100000)
    textLength: Optional[int] = Field(default=None, ge=0)


class ExistingCourseSkill(BaseModel):
    id: int = Field(gt=0)
    name: str = Field(min_length=1, max_length=255)
    description: Optional[str] = None


class CourseSkillExtractionRequest(BaseModel):
    courseTitle: str
    moduleTitle: str
    lessonTitle: str
    existingSkills: List[ExistingCourseSkill] = Field(default_factory=list)
    totalChunks: Optional[int] = Field(default=None, ge=1)
    chunks: List[CourseSkillChunk] = Field(min_length=1)


class SuggestedSkill(BaseModel):
    name: str
    description: str
    confidence: float = Field(ge=0, le=1)
    matchType: Literal["EXISTING", "NEW"]
    existingSkillId: Optional[int] = Field(default=None, gt=0)
    evidenceChunkIds: List[int] = Field(min_length=1)

    @model_validator(mode="after")
    def validate_match(self):
        if self.matchType == "EXISTING" and self.existingSkillId is None:
            raise ValueError("existingSkillId is required for EXISTING skills")
        if self.matchType == "NEW":
            self.existingSkillId = None
        self.evidenceChunkIds = list(dict.fromkeys(self.evidenceChunkIds))
        return self


class CourseSkillExtractionResponse(BaseModel):
    skills: List[SuggestedSkill]
