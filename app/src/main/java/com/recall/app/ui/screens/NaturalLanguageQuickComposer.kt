package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.ui.components.*

/** A fresh form lifetime per sheet, using the existing application ViewModel factory. */
@Composable
internal inline fun <reified T:ViewModel> quickComposerViewModel():T {
    val parent=LocalViewModelStoreOwner.current as HasDefaultViewModelProviderFactory
    val store=remember { ViewModelStore() }
    val owner=remember(parent) { object:ViewModelStoreOwner,HasDefaultViewModelProviderFactory {
        override val viewModelStore=store
        override val defaultViewModelProviderFactory=parent.defaultViewModelProviderFactory
        override val defaultViewModelCreationExtras=parent.defaultViewModelCreationExtras
    } }
    DisposableEffect(store) { onDispose { store.clear() } }
    return viewModel(viewModelStoreOwner=owner)
}

/** Shared write/speak input and Review/Save actions; feature ViewModels own all validation. */
@Composable
internal fun NaturalLanguageQuickComposer(input:String,onInput:(String)->Unit,label:String,placeholder:String,
    focus:FocusRequester,busy:Boolean,error:String?,onReview:()->Unit,onSave:()->Unit,saveEnabled:Boolean?=null,
    onVoiceInput:((String)->Unit)?=null) {
    val keyboard=LocalSoftwareKeyboardController.current
    val accent=MaterialTheme.colorScheme.primary
    val enabled=(saveEnabled ?: input.isNotBlank()) && !busy
    RecallTextField(input,onInput,label,placeholder,minLines=1,singleLine=false,focusRequester=focus,
        placeholderStyle=MaterialTheme.typography.bodyMedium.copy(fontSize=13.sp),trailing={
        // Mic gets its own pill next to the box; same height as a one-line box so the two line up.
        Surface(Modifier.size(50.dp),shape=RoundedCornerShape(14.dp),color=accent.copy(alpha=.14f),border=BorderStroke(1.dp,accent.copy(alpha=.45f))) {
            CompositionLocalProvider(LocalContentColor provides accent) {
                VoiceInputButton(onText={if(!busy){ onInput(it); onVoiceInput?.invoke(it) }},animated=true,modifier=Modifier.fillMaxSize(),onStart={keyboard?.hide()})
            }
        }
    })
    LaunchedEffect(focus) { kotlinx.coroutines.delay(150);focus.requestFocus();keyboard?.show() }
    error?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick=onReview,enabled=enabled,modifier=Modifier.weight(1f).heightIn(min=48.dp)) { Text("Review") }
        Button(onClick=onSave,enabled=enabled,modifier=Modifier.weight(1f).heightIn(min=48.dp)) { Text(if(busy) "Saving…" else "Save") }
    }
}
