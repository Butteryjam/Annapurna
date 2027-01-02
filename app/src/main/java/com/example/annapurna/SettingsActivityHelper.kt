// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT
package com.example.annapurna
import android.content.Context
import android.util.TypedValue
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import java.util.function.Consumer
object SettingsActivityHelper{
@JvmStatic fun setupComposeView(context:Context,composeView:ComposeView,selectedLanguageId:Int,selectedAppearanceId:Int,selectedThemeId:Int,cookingMode:Boolean,translateImports:Boolean,translateImportsEnabled:Boolean,translateImportsSummary:String,includeSourceLink:Boolean,pantryExpiry:Boolean,backupReminder:Boolean,selectedBackupIntervalId:Int,lastBackupText:String,versionName:String,updateStatusText:String,initialScrollY:Int,onBackClick:Runnable,onLanguageSelected:Consumer<Int>,onAppearanceSelected:Consumer<Int>,onThemeSelected:Consumer<Int>,onCookingModeChanged:Consumer<Boolean>,onTranslateImportsChanged:Consumer<Boolean>,onIncludeSourceLinkChanged:Consumer<Boolean>,onPantryExpiryChanged:Consumer<Boolean>,onBackupReminderChanged:Consumer<Boolean>,onBackupIntervalSelected:Consumer<Int>,onExportClick:Runnable,onImportClick:Runnable,onLoadSamplesClick:Runnable,onShareQrClick:Runnable,onDeleteSelectedClick:Runnable,onAboutClick:Runnable,onCheckUpdatesClick:Runnable,onVersionLongClick:Runnable,onScrollChanged:Consumer<Int>){
fun attr(id:Int,fallback:Color):Color{val v=TypedValue();return if(context.theme.resolveAttribute(id,v,true)&&v.data!=0)Color(v.data)else fallback}
val primary=attr(R.attr.kitchenPrimary,Color(0xFFB84A12));val accent=attr(R.attr.kitchenAccent,primary)
val surface=attr(R.attr.kitchenSurface,Color.White);val background=attr(R.attr.kitchenBg,surface)
val tonal=attr(R.attr.kitchenSurfaceTonal,surface);val textMain=attr(R.attr.kitchenTextMain,Color.Black)
val textSecondary=attr(R.attr.kitchenTextSecondary,textMain);val outline=attr(R.attr.kitchenOutline,textSecondary)
val primaryContainer=attr(R.attr.kitchenPrimaryContainer,tonal);val onPrimaryContainer=attr(R.attr.kitchenOnPrimaryContainer,textMain)
val error=attr(androidx.appcompat.R.attr.colorError,Color(0xFFB3261E))
val scheme=lightColorScheme(primary=primary,secondary=accent,background=background,surface=surface,surfaceVariant=tonal,onPrimary=Color.White,onSecondary=Color.White,onBackground=textMain,onSurface=textMain,onSurfaceVariant=textSecondary,primaryContainer=primaryContainer,onPrimaryContainer=onPrimaryContainer,secondaryContainer=tonal,onSecondaryContainer=textMain,outline=outline,outlineVariant=outline,error=error)
composeView.setContent{MaterialTheme(colorScheme=scheme){SettingsScreen(selectedLanguageId,selectedAppearanceId,selectedThemeId,cookingMode,translateImports,translateImportsEnabled,translateImportsSummary,includeSourceLink,pantryExpiry,backupReminder,selectedBackupIntervalId,lastBackupText,versionName,updateStatusText,initialScrollY,{onBackClick.run()},{onLanguageSelected.accept(it)},{onAppearanceSelected.accept(it)},{onThemeSelected.accept(it)},{onCookingModeChanged.accept(it)},{onTranslateImportsChanged.accept(it)},{onIncludeSourceLinkChanged.accept(it)},{onPantryExpiryChanged.accept(it)},{onBackupReminderChanged.accept(it)},{onBackupIntervalSelected.accept(it)},{onExportClick.run()},{onImportClick.run()},{onLoadSamplesClick.run()},{onShareQrClick.run()},{onDeleteSelectedClick.run()},{onAboutClick.run()},{onCheckUpdatesClick.run()},{onVersionLongClick.run()},{onScrollChanged.accept(it)})}}}
}
