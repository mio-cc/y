package cn.yimu.translate;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Models {
    static Translator translator(String from, String to) {
        return Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(from).setTargetLanguage(to).build());
    }

    static Task<Set<String>> installed() {
        try {
            return RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
                .onSuccessTask(models -> {
                    Set<String> languages = new HashSet<>();
                    languages.add("en");
                    for (TranslateRemoteModel model : models) languages.add(model.getLanguage());
                    return Tasks.forResult(languages);
                });
        } catch (IllegalStateException e) {
            return Tasks.forException(e);
        }
    }

    static Task<Void> download(String from, String to) {
        RemoteModelManager manager = RemoteModelManager.getInstance();
        List<Task<Void>> requests = new ArrayList<>();
        for (String language : new String[]{from, to}) {
            if (language.equals("en")) continue;
            TranslateRemoteModel model = new TranslateRemoteModel.Builder(language).build();
            requests.add(manager.download(model, new DownloadConditions.Builder().build()));
        }
        return Tasks.whenAll(requests);
    }

    static Task<Void> remove(String language) {
        TranslateRemoteModel model = new TranslateRemoteModel.Builder(language).build();
        return RemoteModelManager.getInstance().deleteDownloadedModel(model);
    }
}
