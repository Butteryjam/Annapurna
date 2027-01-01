// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class AddRecipeViewModel extends AndroidViewModel {

    public static final class ImportOutcome {
        public final WebRecipeParserUtil.ParsedWebRecipe parsed;
        public final String source;
        public final boolean isAutoTrigger;
        public final boolean failed;
        public final String localThumbnailUri;

        public ImportOutcome(WebRecipeParserUtil.ParsedWebRecipe parsed,
                             String source,
                             boolean isAutoTrigger,
                             boolean failed,
                             String localThumbnailUri) {
            this.parsed = parsed;
            this.source = source;
            this.isAutoTrigger = isAutoTrigger;
            this.failed = failed;
            this.localThumbnailUri = localThumbnailUri != null ? localThumbnailUri : "";
        }
    }

    private final RecipeRepository repository;
    private final MutableLiveData<Boolean> importingState = new MutableLiveData<>(false);
    private final MutableLiveData<ImportOutcome> importOutcome = new MutableLiveData<>(null);
    private AtomicBoolean activeCancelFlag = new AtomicBoolean(false);
    private kotlinx.coroutines.flow.StateFlow<Boolean> importingStateFlow;
    private kotlinx.coroutines.flow.StateFlow<ImportOutcome> importOutcomeStateFlow;

    public AddRecipeViewModel(@NonNull Application application) {
        super(application);
        repository = new RecipeRepository(application);
    }

    public LiveData<RecipeEntity> getRecipeById(int recipeId) {
        return repository.getRecipeById(recipeId);
    }

    public LiveData<List<RecipeLabelEntity>> getAllLabels() {
        return repository.getAllLabels();
    }

    public LiveData<List<RecipeLabelEntity>> getLabelsForRecipe(int recipeId) {
        return repository.getLabelsForRecipe(recipeId);
    }

    public LiveData<Boolean> getImportingState() {
        return importingState;
    }

    public LiveData<ImportOutcome> getImportOutcome() {
        return importOutcome;
    }

    /** Cached StateFlow bridges; same instance on every call. */
    public synchronized kotlinx.coroutines.flow.StateFlow<Boolean> getImportingStateFlow() {
        if (importingStateFlow == null) {
            importingStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    importingState, this, false);
        }
        return importingStateFlow;
    }

    public synchronized kotlinx.coroutines.flow.StateFlow<ImportOutcome> getImportOutcomeStateFlow() {
        if (importOutcomeStateFlow == null) {
            importOutcomeStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    importOutcome, this, null);
        }
        return importOutcomeStateFlow;
    }

    public void clearImportOutcome() {
        importOutcome.setValue(null);
    }

    public void cancelActiveImport() {
        activeCancelFlag.set(true);
        importingState.postValue(false);
    }

    public void startWebImport(String cleanUrl, String source, boolean translateEnabled,
                               String originalHeaderTemplate, String targetLanguage,
                               boolean isAutoTrigger) {
        activeCancelFlag.set(true);
        AtomicBoolean cancelFlag = new AtomicBoolean(false);
        activeCancelFlag = cancelFlag;
        importingState.postValue(true);

        Application app = getApplication();
        ((AnnapurnaApp) app).getDiskIOExecutor().execute(() -> {
            try {
                WebRecipeParserUtil.ParsedWebRecipe parsed =
                        AddRecipeImportHelper.fetchAndParseRecipe(
                                app,
                                cleanUrl,
                                source,
                                translateEnabled,
                                originalHeaderTemplate,
                                targetLanguage,
                                cancelFlag
                        );
                if (cancelFlag.get()) {
                    importingState.postValue(false);
                    return;
                }
                // Eagerly persist remote CDN thumbnail locally; probe maxresdefault for YouTube first.
                String localThumb = "";
                if (parsed.thumbnailUrl != null && RemoteThumbnailSaver.isRemoteThumbnail(parsed.thumbnailUrl)) {
                    String candidateUrl = parsed.thumbnailUrl;
                    if (candidateUrl.contains("img.youtube.com/vi/")
                            && (candidateUrl.contains("/hqdefault.jpg") || candidateUrl.contains("/mqdefault.jpg"))) {
                        String hdUrl = candidateUrl
                                .replace("/hqdefault.jpg", "/maxresdefault.jpg")
                                .replace("/mqdefault.jpg", "/maxresdefault.jpg");
                        String hdSaved = RemoteThumbnailSaver.saveThumbnailLocally(app, hdUrl);
                        if (hdSaved != null) {
                            localThumb = hdSaved;
                            parsed.thumbnailUrl = hdUrl;
                        }
                    }
                    if (localThumb.isEmpty()) {
                        String saved = RemoteThumbnailSaver.saveThumbnailLocally(app, candidateUrl);
                        if (saved != null) localThumb = saved;
                    }
                }
                importingState.postValue(false);
                importOutcome.postValue(new ImportOutcome(parsed, source, isAutoTrigger, false, localThumb));
            } catch (Exception e) {
                if (!cancelFlag.get()) {
                    importingState.postValue(false);
                    importOutcome.postValue(new ImportOutcome(null, source, isAutoTrigger, true, ""));
                }
            }
        });
    }

    public void createLabel(String name) {
        repository.createLabel(name);
    }

    public void insertWithLabels(RecipeEntity recipe, List<String> labelNames) {
        repository.insertWithLabels(recipe, labelNames);
    }

    public void updateWithLabels(RecipeEntity recipe, List<String> labelNames) {
        repository.updateWithLabels(recipe, labelNames);
    }

    public void checkDuplicateByImportUrl(String url, int excludeId, RecipeRepository.DuplicateRecipeCallback callback) {
        repository.findDuplicateRecipeByImportUrl(url, excludeId, callback);
    }

    @Override
    protected void onCleared() {
        activeCancelFlag.set(true);
    }
}
