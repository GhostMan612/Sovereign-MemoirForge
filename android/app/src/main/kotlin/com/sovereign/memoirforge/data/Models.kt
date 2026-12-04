// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

enum class GrillingPreset { PORCH, INVESTIGATIVE, SENSORY, CHRONOLOGICAL }
enum class SessionStatus { RECORDING, TRANSCRIBED, DISTILLED }
enum class Speaker { USER, ORB }
enum class Confidence { VERIFIED, FUZZY, LORE }
enum class EntityType { PERSON, PLACE, EVENT }

data class Session(
    val id: Long, val title: String, val preset: GrillingPreset,
    val startedAt: Long, val endedAt: Long?, val status: SessionStatus
)
data class Utterance(
    val id: Long, val sessionId: Long, val speaker: Speaker, val verbatimText: String,
    val audioPath: String?, val startMs: Long, val endMs: Long,
    val confidence: Confidence, val createdAt: Long
)
data class Chapter(val id: Long, val orderIndex: Int, val title: String, val eraLabel: String, val summaryMd: String)
data class Scene(
    val id: Long, val chapterId: Long?, val title: String, val yearStart: Int?, val yearEnd: Int?,
    val polishedMd: String, val sourceUtteranceIds: List<Long>, val updatedAt: Long
)
data class Entity(
    val id: Long, val type: EntityType, val realName: String, val pseudonym: String,
    val relationship: String, val notesMd: String
)
data class EntityMention(
    val id: Long, val entityId: Long, val utteranceId: Long, val sceneId: Long?,
    val mentionedAge: Int?, val mentionedYear: Int?
)
data class YearConflict(val entityName: String, val priorYear: Int, val newYear: Int)
data class OpenLoop(
    val id: Long, val question: String, val topicTag: String, val priority: Int,
    val resolvedByUtteranceId: Long?, val createdAt: Long
)
data class CrutchWord(val phrase: String, val category: String, val coachingTip: String)
data class Lexeme(
    val word: String, val pos: String, val definition: String, val etymology: String,
    val syllables: Int, val sensoryDomain: String
)
data class ProustPrompt(val eraTag: String, val sense: String, val promptText: String)
data class VaultSnapshot(
    val sessions: List<Session> = emptyList(),
    val utterances: List<Utterance> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    val entities: List<Entity> = emptyList(),
    val openLoops: List<OpenLoop> = emptyList()
)
