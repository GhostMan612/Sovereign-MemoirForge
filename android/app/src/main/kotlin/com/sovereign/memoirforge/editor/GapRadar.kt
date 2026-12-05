// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.data.Entity
import com.sovereign.memoirforge.data.EntityMentionView
import com.sovereign.memoirforge.data.EntityType
import com.sovereign.memoirforge.data.GapRadar
import com.sovereign.memoirforge.data.OpenLoop
import com.sovereign.memoirforge.data.TimelineConflict
import com.sovereign.memoirforge.data.VaultSnapshot
import java.util.Locale

object GapRadarBuilder {
    fun build(snapshot: VaultSnapshot): GapRadar {
        val loops = snapshot.openLoops
            .filter { it.resolvedByUtteranceId == null }
            .sortedWith(compareBy<OpenLoop> { it.priority }.thenBy { it.createdAt }.thenBy { it.id })
        val conflicts = snapshot.entities.flatMap { entity ->
            val mentions = snapshot.mentions
                .filter { it.entityId == entity.id }
                .distinctBy { mention -> listOf(mention.utteranceId, mention.mentionedYear, mention.mentionedAge) }
            when (entity.type) {
                EntityType.EVENT -> eventConflicts(entity, mentions)
                EntityType.PERSON -> personConflicts(entity, mentions)
                EntityType.PLACE -> emptyList()
            }
        }.sortedWith(compareBy<TimelineConflict> { it.entityName.lowercase(Locale.ROOT) }
            .thenBy { it.first.mentionedYear ?: Int.MAX_VALUE }
            .thenBy { it.second.mentionedYear ?: Int.MAX_VALUE }
            .thenBy { it.first.utteranceId }
            .thenBy { it.second.utteranceId })
        return GapRadar(conflicts, loops)
    }

    private fun eventConflicts(entity: Entity, mentions: List<EntityMentionView>): List<TimelineConflict> {
        val byYear = mentions.filter { it.mentionedYear != null }
            .groupBy { it.mentionedYear!! }
            .toSortedMap()
        val years = byYear.keys.toList()
        return years.indices.flatMap { first ->
            (first + 1 until years.size).map { second ->
                val firstYear = years[first]
                val secondYear = years[second]
                val earlier = byYear.getValue(firstYear).minBy { it.utteranceId }
                val later = byYear.getValue(secondYear).minBy { it.utteranceId }
                TimelineConflict(entity.id, entity.realName, entity.type, earlier, later,
                    "${entity.realName} is remembered in $firstYear and again in $secondYear. " +
                        "Keep the source that belongs to the event.")
            }
        }
    }

    private fun personConflicts(entity: Entity, mentions: List<EntityMentionView>): List<TimelineConflict> {
        val byBirthYear = mentions.filter { it.mentionedYear != null && it.mentionedAge != null }
            .groupBy { it.mentionedYear!! - it.mentionedAge!! }
            .toSortedMap()
        val clusters = mutableListOf<MutableList<Pair<Int, EntityMentionView>>>()
        byBirthYear.forEach { (birthYear, group) ->
            val representative = group.minBy { it.utteranceId }
            val current = clusters.lastOrNull()
            if (current != null && birthYear - current.last().first <= 1) {
                current += birthYear to representative
            } else {
                clusters += mutableListOf(birthYear to representative)
            }
        }
        return clusters.zipWithNext().map { (earlierCluster, laterCluster) ->
            val (earlierBirth, earlier) = earlierCluster.minBy { it.second.utteranceId }
            val (laterBirth, later) = laterCluster.minBy { it.second.utteranceId }
            TimelineConflict(entity.id, entity.realName, entity.type, earlier, later,
                "Age and year imply birth years $earlierBirth and $laterBirth for ${entity.realName}. " +
                    "One of these sources needs a correction.")
        }
    }
}
