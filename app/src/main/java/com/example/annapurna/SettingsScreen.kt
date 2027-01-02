// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT
package com.example.annapurna
import android.widget.ImageView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
private data class RadioOption(val id:Int,val labelRes:Int,val tag:String,val swatchRes:Int?=null)
@Composable fun SettingsScreen(selectedLanguageId:Int,selectedAppearanceId:Int,selectedThemeId:Int,cookingMode:Boolean,translateImports:Boolean,translateImportsEnabled:Boolean,translateImportsSummary:String,includeSourceLink:Boolean,pantryExpiry:Boolean,backupReminder:Boolean,selectedBackupIntervalId:Int,lastBackupText:String,versionName:String,updateStatusText:String,initialScrollY:Int,onBackClick:()->Unit,onLanguageSelected:(Int)->Unit,onAppearanceSelected:(Int)->Unit,onThemeSelected:(Int)->Unit,onCookingModeChanged:(Boolean)->Unit,onTranslateImportsChanged:(Boolean)->Unit,onIncludeSourceLinkChanged:(Boolean)->Unit,onPantryExpiryChanged:(Boolean)->Unit,onBackupReminderChanged:(Boolean)->Unit,onBackupIntervalSelected:(Int)->Unit,onExportClick:()->Unit,onImportClick:()->Unit,onLoadSamplesClick:()->Unit,onShareQrClick:()->Unit,onDeleteSelectedClick:()->Unit,onAboutClick:()->Unit,onCheckUpdatesClick:()->Unit,onVersionLongClick:()->Unit,onScrollChanged:(Int)->Unit){
var language by remember(selectedLanguageId){mutableIntStateOf(selectedLanguageId)}
var appearance by remember(selectedAppearanceId){mutableIntStateOf(selectedAppearanceId)}
var theme by remember(selectedThemeId){mutableIntStateOf(selectedThemeId)}
var cooking by remember(cookingMode){mutableStateOf(cookingMode)}
var translate by remember(translateImports){mutableStateOf(translateImports)}
var includeSource by remember(includeSourceLink){mutableStateOf(includeSourceLink)}
var pantry by remember(pantryExpiry){mutableStateOf(pantryExpiry)}
var reminder by remember(backupReminder){mutableStateOf(backupReminder)}
var interval by remember(selectedBackupIntervalId){mutableIntStateOf(selectedBackupIntervalId)}
val scrollState=rememberScrollState(initialScrollY)
LaunchedEffect(scrollState){snapshotFlow{scrollState.value}.collect{onScrollChanged(it)}}
Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(scrollState).padding(20.dp).testTag("scrollViewSettings")){
Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()){
IconButton(onBackClick,Modifier.size(48.dp).testTag("btnBack")){Icon(painterResource(R.drawable.ic_back),stringResource(R.string.desc_back),tint=MaterialTheme.colorScheme.onBackground)}
Spacer(Modifier.width(8.dp))
Text(stringResource(R.string.title_settings),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onBackground,modifier=Modifier.semantics{heading()})}
GroupLabel(R.string.settings_group_personalization)
SectionTitle(R.string.settings_language_header)
SettingsCard{RadioOptions(listOf(RadioOption(R.id.rbLanguageSystem,R.string.language_system,"rbLanguageSystem"),RadioOption(R.id.rbLanguageEnglish,R.string.language_english,"rbLanguageEnglish"),RadioOption(R.id.rbLanguageHindi,R.string.language_hindi,"rbLanguageHindi"),RadioOption(R.id.rbLanguageMarathi,R.string.language_marathi,"rbLanguageMarathi"),RadioOption(R.id.rbLanguageGujarati,R.string.language_gujarati,"rbLanguageGujarati"),RadioOption(R.id.rbLanguageTamil,R.string.language_tamil,"rbLanguageTamil"),RadioOption(R.id.rbLanguageBengali,R.string.language_bengali,"rbLanguageBengali")),language){language=it;onLanguageSelected(it)}}
SectionTitle(R.string.settings_appearance_header,24)
SettingsCard{RadioOptions(listOf(RadioOption(R.id.rbAppearanceSystem,R.string.theme_mode_system,"rbAppearanceSystem"),RadioOption(R.id.rbAppearanceLight,R.string.theme_mode_light,"rbAppearanceLight"),RadioOption(R.id.rbAppearanceDark,R.string.theme_mode_dark,"rbAppearanceDark")),appearance){appearance=it;onAppearanceSelected(it)}}
SectionTitle(R.string.settings_theme_header,24)
SettingsCard{ThemePreview();Spacer(Modifier.height(10.dp));RadioOptions(listOf(RadioOption(R.id.rbKesar,R.string.theme_kesar,"rbKesar",R.drawable.bg_swatch_kesar),RadioOption(R.id.rbTulsi,R.string.theme_tulsi,"rbTulsi",R.drawable.bg_swatch_tulsi),RadioOption(R.id.rbMitti,R.string.theme_mitti,"rbMitti",R.drawable.bg_swatch_mitti),RadioOption(R.id.rbMasala,R.string.theme_masala,"rbMasala",R.drawable.bg_swatch_masala),RadioOption(R.id.rbHaldi,R.string.theme_haldi,"rbHaldi",R.drawable.bg_swatch_haldi)),theme){theme=it;onThemeSelected(it)}}
GroupLabel(R.string.settings_group_kitchen,28)
SectionTitle(R.string.settings_cooking_assistance)
SettingsCard{SwitchRow(R.string.settings_cooking_mode_label,cooking,"switchCookingMode"){cooking=it;onCookingModeChanged(it)}}
SectionTitle(R.string.settings_import_header,24)
SettingsCard{SwitchRow(R.string.settings_translate_imports_label,translate,"switchTranslateImports",translateImportsEnabled){translate=it;onTranslateImportsChanged(it)};SummaryText(translateImportsSummary)}
SectionTitle(R.string.settings_sharing_header,24)
SettingsCard{SwitchRow(R.string.settings_include_source_link_label,includeSource,"switchIncludeSourceLink"){includeSource=it;onIncludeSourceLinkChanged(it)};SummaryText(stringResource(R.string.settings_include_source_link_summary))}
SectionTitle(R.string.settings_pantry_expiry_header,24)
SettingsCard{SwitchRow(R.string.settings_pantry_expiry_label,pantry,"switchPantryExpiryNotifications"){pantry=it;onPantryExpiryChanged(it)};SummaryText(stringResource(R.string.settings_pantry_expiry_summary))}
SectionTitle(R.string.settings_backup_header,24)
SettingsCard{
SwitchRow(R.string.settings_backup_reminder_label,reminder,"switchBackupReminder"){reminder=it;onBackupReminderChanged(it)}
SummaryText(stringResource(R.string.settings_backup_reminder_summary));SummaryText(lastBackupText);Spacer(Modifier.height(6.dp))
RadioOptions(listOf(RadioOption(R.id.rbBackupReminder7,R.string.settings_backup_reminder_interval_7,"rbBackupReminder7"),RadioOption(R.id.rbBackupReminder14,R.string.settings_backup_reminder_interval_14,"rbBackupReminder14"),RadioOption(R.id.rbBackupReminder30,R.string.settings_backup_reminder_interval_30,"rbBackupReminder30"),RadioOption(R.id.rbBackupReminder90,R.string.settings_backup_reminder_interval_90,"rbBackupReminder90")),interval,reminder){interval=it;onBackupIntervalSelected(it)}
Spacer(Modifier.height(10.dp))
Button(onExportClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnExportJson"),shape=RoundedCornerShape(12.dp)){Text(stringResource(R.string.btn_export_json))}
Spacer(Modifier.height(10.dp))
FilledTonalButton(onImportClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnImportJson"),shape=RoundedCornerShape(12.dp)){Text(stringResource(R.string.btn_import_json))}
Spacer(Modifier.height(10.dp))
OutlinedButton(onLoadSamplesClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnLoadSamples"),shape=RoundedCornerShape(12.dp)){Text(stringResource(R.string.btn_load_sample_recipes))}
Spacer(Modifier.height(10.dp))
FilledTonalButton(onShareQrClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnShareQr"),shape=RoundedCornerShape(12.dp)){Text(stringResource(R.string.share_qr_dialog_title))}
Spacer(Modifier.height(10.dp))
OutlinedButton(onDeleteSelectedClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnClearData"),shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error),border=BorderStroke(1.dp,MaterialTheme.colorScheme.error)){Text(stringResource(R.string.action_delete_selected_recipes))}}
SectionTitle(R.string.section_about,24)
SettingsCard{
FilledTonalButton(onAboutClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnAboutUs"),shape=RoundedCornerShape(12.dp)){Text(stringResource(R.string.title_about))}
Spacer(Modifier.height(10.dp))
OutlinedButton(onCheckUpdatesClick,Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("btnCheckUpdates"),shape=RoundedCornerShape(12.dp)){Text(stringResource(R.string.action_check_for_updates))}
Spacer(Modifier.height(12.dp))
Text(stringResource(R.string.version_label,versionName),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("txtAppVersion").combinedClickable(onClick={},onLongClick=onVersionLongClick).wrapContentHeight(Alignment.CenterVertically).padding(8.dp))
if(updateStatusText.isNotEmpty())Text(updateStatusText,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Medium,color=MaterialTheme.colorScheme.primary,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().testTag("txtUpdateStatus"))}
Spacer(Modifier.height(24.dp))}}}
@Composable private fun GroupLabel(labelRes:Int,top:Int=24){Text(stringResource(labelRes),style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(top=top.dp).semantics{heading()})}
@Composable private fun SectionTitle(labelRes:Int,top:Int=6){Text(stringResource(labelRes),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onBackground,modifier=Modifier.padding(top=top.dp,bottom=10.dp).semantics{heading()})}
@Composable private fun SettingsCard(content:@Composable ColumnScope.()->Unit){Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){Column(Modifier.padding(16.dp),content=content)}}
@Composable private fun ThemePreview(){Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal=12.dp,vertical=10.dp)){PreviewDot(MaterialTheme.colorScheme.primary);Spacer(Modifier.width(6.dp));PreviewDot(MaterialTheme.colorScheme.secondary);Text(stringResource(R.string.settings_theme_preview),style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Medium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f).padding(start=10.dp));Box(Modifier.size(28.dp,14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer))}}
@Composable private fun PreviewDot(color:Color){Box(Modifier.size(14.dp).clip(CircleShape).background(color))}
@Composable private fun RadioOptions(options:List<RadioOption>,selectedId:Int,enabled:Boolean=true,onSelected:(Int)->Unit){Column(Modifier.selectableGroup()){options.forEach{option->Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag(option.tag).selectable(selected=option.id==selectedId,enabled=enabled,role=Role.RadioButton){onSelected(option.id)}.padding(vertical=6.dp)){RadioButton(option.id==selectedId,null,enabled=enabled);Text(stringResource(option.labelRes),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=.38f),modifier=Modifier.weight(1f).padding(start=8.dp));option.swatchRes?.let{res->AndroidView(factory={ctx->ImageView(ctx).apply{setImageResource(res)}},modifier=Modifier.size(width=48.dp,height=20.dp))}}}}}
@Composable private fun SwitchRow(labelRes:Int,checked:Boolean,tag:String,enabled:Boolean=true,onCheckedChange:(Boolean)->Unit){Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag(tag)){Text(stringResource(labelRes),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=.38f),modifier=Modifier.weight(1f).padding(end=12.dp));Switch(checked,onCheckedChange,enabled=enabled)}}
@Composable private fun SummaryText(text:String){Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.fillMaxWidth().padding(top=6.dp))}
