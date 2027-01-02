package fi.radioplus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stores user-added logo repositories and remembered per-station logo choices.
 *
 * <p>If a station has a custom logo, a remembered choice identifies the source of
 * that logo. Importing or removing a logo by hand therefore forgets it.</p>
 */
final class LogoRepositoryStore {
    private static final String PREFS = "radio_plus_logo_repositories";
    private static final String KEY_REPOSITORIES = "repositories";
    private static final String CHOICE_PREFIX = "choice:";
    /** Followed by the station name, because another name can have better matches. */
    private static final String SKIPPED = "skipped:";

    static final class Repository {
        final String url, name;

        Repository(String url, String name) {
            this.url = url;
            this.name = name;
        }
    }

    private final SharedPreferences preferences;

    LogoRepositoryStore(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    List<Repository> load() {
        ArrayList<Repository> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(preferences.getString(KEY_REPOSITORIES, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                result.add(new Repository(item.getString("url"), item.getString("name")));
            }
        } catch (JSONException error) {
            Log.w("JunsunRadioPlus", "Logo repositories could not be read");
        }
        return result;
    }

    /** Adding a known address again only updates its name. */
    void save(Repository repository) {
        List<Repository> repositories = load();
        for (int i = 0; i < repositories.size(); i++) {
            if (repositories.get(i).url.equals(repository.url)) {
                repositories.set(i, repository);
                persist(repositories, preferences.edit());
                return;
            }
        }
        repositories.add(repository);
        persist(repositories, preferences.edit());
    }

    void remove(String url) {
        List<Repository> repositories = load();
        repositories.removeIf(item -> item.url.equals(url));
        String prefix = LogoIndex.urlId(url) + ":";
        SharedPreferences.Editor editor = preferences.edit();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (entry.getKey().startsWith(CHOICE_PREFIX) && entry.getValue() instanceof String
                    && ((String) entry.getValue()).startsWith(prefix)) editor.remove(entry.getKey());
        }
        persist(repositories, editor);
    }

    /** Choices store repositoryId:imageId. Neither part contains the original URL. */
    String choiceId(FavoriteStation station) {
        String value = preferences.getString(choiceKey(station), null);
        if (value == null || value.startsWith(SKIPPED)) return null;
        int split = value.indexOf(':');
        return split < 0 ? null : value.substring(split + 1);
    }

    boolean skipped(FavoriteStation station) {
        return (SKIPPED + station.name).equals(preferences.getString(choiceKey(station), null));
    }

    void choose(FavoriteStation station, LogoIndex.Logo logo) {
        String choice = logo.repositoryId + ":" + LogoIndex.urlId(logo.url);
        preferences.edit().putString(choiceKey(station), choice).apply();
    }

    void skip(FavoriteStation station) {
        preferences.edit().putString(choiceKey(station), SKIPPED + station.name).apply();
    }

    void forgetChoice(FavoriteStation station) {
        preferences.edit().remove(choiceKey(station)).apply();
    }

    static void forgetChoice(Context context, FavoriteStation station) {
        new LogoRepositoryStore(context).forgetChoice(station);
    }

    private static String choiceKey(FavoriteStation station) {
        return CHOICE_PREFIX + station.key();
    }

    private void persist(List<Repository> repositories, SharedPreferences.Editor editor) {
        JSONArray array = new JSONArray();
        try {
            for (Repository item : repositories) {
                array.put(new JSONObject().put("url", item.url).put("name", item.name));
            }
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        editor.putString(KEY_REPOSITORIES, array.toString()).apply();
    }
}
