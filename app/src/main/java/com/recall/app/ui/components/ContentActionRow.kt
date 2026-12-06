package com.recall.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The card's contextual action (Save, Edit, ...); callers own all behavior. Delete and Share are not here: cards
 * handle them with swipe gestures (see [SwipeActionCard]).
 * Give [centerIcon] in narrow grid cards: the centre action then becomes an icon button (the text label has no room there).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContentActionRow(centerLabel:String?,onCenter:(()->Unit)?,enabled:Boolean=true,centerEnabled:Boolean=true,extra:(@Composable ()->Unit)?=null,centerIcon:ImageVector?=null) {
    val colors=MaterialTheme.colorScheme
    if(centerIcon!=null && centerLabel!=null && onCenter!=null) {
        val centerOn=enabled && centerEnabled
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(0.dp)) {
            CardUtilityButton(onCenter,centerIcon,centerLabel,Color.Transparent,Color.Transparent,Color.Unspecified,centerOn)
            extra?.invoke()
        }
        return
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(0.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        if(centerLabel!=null) {
            if(onCenter==null)Text(centerLabel,modifier=Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,color=colors.onSurfaceVariant)
            else Box(Modifier.weight(1f).padding(3.dp).height(38.dp).clip(CardButtonShape).background(cardButtonContainer(enabled && centerEnabled))
                .clickable(enabled=enabled && centerEnabled,role=Role.Button,onClick=onCenter),
                contentAlignment=androidx.compose.ui.Alignment.Center) {
                Text(centerLabel,style=MaterialTheme.typography.labelLarge,maxLines=1,
                    overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    color=cardButtonContent(enabled && centerEnabled))
            }
        }
        extra?.invoke()
    }
}
/** Slim pill for a card's single action (e.g. Save) that sits beside another control on the same row. */
@Composable
fun SlimCardButton(label:String,icon:ImageVector,onClick:()->Unit,enabled:Boolean=true) {
    Row(Modifier.padding(3.dp).height(36.dp).clip(CardButtonShape).background(cardButtonContainer(enabled))
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=14.dp),
        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Icon(icon,null,tint=cardButtonContent(enabled),modifier=Modifier.size(16.dp))
        Text(label,style=MaterialTheme.typography.labelLarge,maxLines=1,color=cardButtonContent(enabled))
    }
}
/**
 * Archive button for the multi-select toolbar. Cards have no archive icon of their own;
 * archiving a whole Library card and the Archive screen are unchanged.
 */
@Composable
fun SelectionArchiveAction(onClick:()->Unit,description:String="Archive") {
    val colors=MaterialTheme.colorScheme
    CardUtilityButton(onClick,Icons.Outlined.Inventory2,description,Color.Transparent,Color.Transparent,Color.Unspecified)
}
/** Delete icon for toolbars and edit screens. Library cards use swipe instead (see [SwipeActionCard]). */
@Composable
fun DeleteAction(onClick:()->Unit,description:String="Delete",enabled:Boolean=true) {
    CardUtilityButton(onClick,Icons.Outlined.Delete,description,Color.Transparent,Color.Transparent,Color.Unspecified,enabled)
}

/** Shared look for every button inside a card: soft tonal rounded square. */
val CardButtonShape = RoundedCornerShape(14.dp)
@Composable
fun cardButtonContainer(enabled:Boolean=true):Color = MaterialTheme.colorScheme.onSurface.copy(alpha=if(enabled) .24f else .10f)

/** Light, neutral icon/label colour shared by every card button. */
@Composable
fun cardButtonContent(enabled:Boolean=true):Color = MaterialTheme.colorScheme.onSurface.copy(alpha=if(enabled) .88f else .38f)

/**
 * Icon-only card button: tonal rounded square with a 48 dp touch area. [background] and [border] are accepted so
 * existing callers keep compiling; the container colour now comes from [cardButtonContainer] so all card buttons match.
 */
@Composable
fun CardUtilityButton(onClick:()->Unit,icon:ImageVector,description:String,background:Color,border:Color,foreground:Color,enabled:Boolean=true,size:androidx.compose.ui.unit.Dp=38.dp) {
    Box(Modifier.padding(3.dp).size(size).clip(CardButtonShape).background(cardButtonContainer(enabled)).clickable(enabled=enabled,role=Role.Button,onClick=onClick),
        contentAlignment=androidx.compose.ui.Alignment.Center) {
        Icon(icon,description,tint=if(foreground==Color.Unspecified) cardButtonContent(enabled) else foreground,modifier=Modifier.size(18.dp))
    }
}
