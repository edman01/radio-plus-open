package fi.radioplus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The repository addresses the user added, in the order they were added. */
final class LogoRepositoryStore {
    private static final String KEY = "repositories";

    static final class Repository {
        final String url, name;

        Repository(String url, String name) {
            this.url = url;
            this.name = name;
        }
    }

    private final SharedPreferences preferences;

    LogoRepositoryStore(Context context) {
        preferences = context.getSharedPreferences("radio_plus_logo_repositories", Context.MODE_PRIVATE);
    }

    List<Repository> load() {
        ArrayList<Repository> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(preferences.getString(KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                result.add(new Repository(item.getString("url"), item.getString("name")));
            }
        } catch (JSONException error) {
            Log.w("JunsunRadioPlus", "Logo repositories could not be read", error);
        }
        return result;
    }

    /** Adding a known address again only updates its name. */
    void save(Repository repository) {
        List<Repository> repositories = load();
        for (int i = 0; i < repositories.size(); i++) {
            if (repositories.get(i).url.equals(repository.url)) {
                repositories.set(i, repository);
                persist(repositories);
                return;
            }
        }
        repositories.add(repository);
        persist(repositories);
    }

    void remove(String url) {
        List<Repository> repositories = load();
        repositories.removeIf(item -> item.url.equals(url));
        persist(repositories);
    }

    private void persist(List<Repository> repositories) {
        JSONArray array = new JSONArray();
        try {
            for (Repository item : repositories) {
                array.put(new JSONObject().put("url", item.url).put("name", item.name));
            }
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        preferences.edit().putString(KEY, array.toString()).apply();
    }
}
