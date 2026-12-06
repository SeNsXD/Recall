package com.recall.app.ui.screens
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.RecallSearchResult
import com.recall.app.data.local.KnowledgeType
import com.recall.app.model.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

enum class RecallEmpty{NothingRemembered,NoMemories,NoThings,NoMatches,NotSupportedYet}
data class RecallUiState(val filter:RecallFilter=RecallFilter.All,val results:List<RecallSearchResult>?=null,val empty:RecallEmpty?=null)
@OptIn(ExperimentalCoroutinesApi::class)
class RecallViewModel(app:Application):AndroidViewModel(app){private val a=app as RecallApplication;private val search=a.recallSearch;private val _query=MutableStateFlow("");val query=_query.asStateFlow();private val filter=MutableStateFlow(RecallFilter.All)
 val state=combine(_query,filter){q,f->q to f}.flatMapLatest{(q,f)->val flow=when(f.type){null->search.searchAll(q);MemoryType.Note->search.searchMemories(q);MemoryType.Thing->search.searchThings(q);MemoryType.Reminder->search.searchReminders(q);MemoryType.File->search.searchFiles(q);MemoryType.Screenshot->search.searchKnowledge(q,KnowledgeType.SCREENSHOT);MemoryType.Receipt->search.searchKnowledge(q,KnowledgeType.RECEIPT)};combine(flow,a.libraryCardStateRepository.lockedKeys){items,locked->items.filterNot{item->item.lockKeys.any(locked::contains)}}.map{RecallUiState(f,it,if(it.isEmpty())if(q.isBlank())RecallEmpty.NothingRemembered else RecallEmpty.NoMatches else null)}}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),RecallUiState())
 fun photoFile(path:String)=a.thingRepository.photoFile(path);fun file(path:String)=a.fileRepository.file(path);fun onQueryChange(q:String){_query.value=q};fun onFilterChange(f:RecallFilter){filter.value=f}}
