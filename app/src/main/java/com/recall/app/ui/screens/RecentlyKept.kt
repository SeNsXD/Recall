package com.recall.app.ui.screens

import com.recall.app.data.RecallSearchResult
import com.recall.app.data.customCardKey
import com.recall.app.data.local.*
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.theme.RecallCategory

/** Presentation of saved content only, never credentials or Replay's internal events. */
data class RecentlyKeptItem(val key:String,val createdAt:Long,val title:String,val typeLabel:String,val route:String,
    val lockKeys:Set<String>,val category:RecallCategory?=null,val detail:String?=null,val scheduledAt:Long?=null,
    val customIcon:String?=null,val customAccent:String?=null,val amount:Double?=null)

internal fun allRecentlyKept(results:List<RecallSearchResult>,cards:List<CustomLibraryCardEntity>,entries:List<CustomLibraryEntryEntity>,locks:Set<String>):List<RecentlyKeptItem> {
    val built=results.mapNotNull { result ->
        when(result) {
            is RecallSearchResult.MemoryResult -> RecentlyKeptItem(result.key,result.createdAt,result.memory.title,"Saved Note",Routes.editMemory(result.memory.id),setOf(result.key,"category-SaveSomething"))
            is RecallSearchResult.ThingResult -> RecentlyKeptItem(result.key,result.createdAt,result.thing.name,"Where I Put It",Routes.editThing(result.thing.id),setOf(result.key,"category-Things"),null,result.thing.location)
            is RecallSearchResult.ReminderResult -> RecentlyKeptItem(result.key,result.createdAt,result.reminder.title,"Reminder",Routes.reminderForm(result.reminder.id.toString()),setOf(result.key),scheduledAt=result.reminder.scheduledAt)
            is RecallSearchResult.FileResult -> RecentlyKeptItem(result.key,result.createdAt,result.file.displayName,"File",Routes.library("Files", result.file.folderId?.let { "folder-$it" }),result.lockKeys,RecallCategory.Files)
            is RecallSearchResult.KnowledgeResult -> {
                val item=result.item
                val category=result.category() ?: return@mapNotNull null
                // Ignore already expired copies, but include actual newly added screenshot content.
                if(item.type==KnowledgeType.SCREENSHOT.name && item.expiresAt?.let { it<=System.currentTimeMillis() } == true)return@mapNotNull null
                RecentlyKeptItem(result.key,result.createdAt,item.title,when(category) {
                    RecallCategory.Receipts -> "Receipt";RecallCategory.Warranties -> "Warranty";RecallCategory.Subscriptions -> "Subscription";RecallCategory.Screenshots -> "Screenshot";else -> category.label
                },Routes.library(category.name),setOf(result.key,"category-${category.name}"),category,amount=item.amount)
            }
        }
    }
    val custom=entries.mapNotNull { entry ->
        val card=cards.firstOrNull { it.id==entry.cardId } ?: return@mapNotNull null
        RecentlyKeptItem("custom-entry-${entry.id}",entry.createdAt,entry.title,"Custom · ${card.name}",Routes.customLibrary(card.id),setOf(customCardKey(card.id)),customIcon=card.iconId,customAccent=card.accentId)
    }
    return (built+custom).filter { it.lockKeys.none(locks::contains) }
        .sortedWith(compareByDescending<RecentlyKeptItem> { it.createdAt }.thenBy { it.key })
}

internal fun recentlyKept(results:List<RecallSearchResult>,cards:List<CustomLibraryCardEntity>,entries:List<CustomLibraryEntryEntity>,locks:Set<String>):List<RecentlyKeptItem> =
    allRecentlyKept(results,cards,entries,locks).take(3)
