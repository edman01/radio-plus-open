package fi.radioplus.app;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;

import java.util.Locale;

final class AppLanguage {
    static final String ENGLISH = "en";
    static final String FINNISH = "fi";
    static final String AUTO = "auto";
    private static final String[] CODES = {
            "en", "fi", "de", "fr", "es", "pt", "it", "sv", "pl", "nl", "tr", "cs", "ro", "el", "hu", "uk", "sk",
            "bg", "hr", "sl", "sr-Latn", "et", "lv", "lt", "da", "nb", "ar", "id", "ms", "vi", "th", "sq",
            "bs", "he", "is", "kk", "ja", "ko", "hi", "fil"
    };
    private static final String[] NAMES = {
            "English", "Suomi", "Deutsch", "Français", "Español", "Português", "Italiano", "Svenska", "Polski",
            "Nederlands", "Türkçe", "Čeština", "Română", "Ελληνικά", "Magyar", "Українська", "Slovenčina",
            "Български", "Hrvatski", "Slovenščina", "Srpski (latinica)", "Eesti", "Latviešu", "Lietuvių",
            "Dansk", "Norsk bokmål", "العربية", "Bahasa Indonesia", "Bahasa Melayu", "Tiếng Việt", "ไทย",
            "Shqip", "Bosanski", "עברית", "Íslenska", "Қазақша", "日本語", "한국어", "हिन्दी", "Filipino"
    };

    static String[] codes() { return CODES.clone(); }
    static String[] names() { return NAMES.clone(); }

    // The automatic option is a preference, not an extra language.
    static String[] options(Context context) {
        String[] result = new String[NAMES.length + 1];
        result[0] = context.getString(R.string.language_automatic);
        System.arraycopy(NAMES, 0, result, 1, NAMES.length);
        return result;
    }

    private static int index(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return i;
        return -1;
    }

    static int selectedIndex(Context context) { return index(selection(context)) + 1; }

    static String displayName(Context context) {
        String name = NAMES[index(get(context))];
        return AUTO.equals(selection(context))
                ? context.getString(R.string.language_automatic) + " · " + name : name;
    }

    private static final String PREFERENCES = "radio_plus_ui";
    private static final String KEY_LANGUAGE = "app_language";

    private AppLanguage() {
    }

    static String selection(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, AUTO);
    }

    static String get(Context context) {
        String choice = selection(context);
        if (!AUTO.equals(choice)) return normalize(choice);
        // An Activity may already have a language override. Read from the application instead.
        Context app = context.getApplicationContext();
        return resolve((app != null ? app : context).getResources().getConfiguration().getLocales());
    }

    static String resolve(LocaleList locales) {
        for (int i = 0; i < locales.size(); i++) {
            String code = supportedCode(locales.get(i));
            if (code != null) return code;
        }
        return ENGLISH;
    }

    static boolean isFinnish(Context context) {
        return FINNISH.equals(get(context));
    }

    static boolean set(Context context, String language) {
        String normalized = AUTO.equals(language) ? AUTO : normalize(language);
        if (normalized.equals(selection(context))) {
            return false;
        }
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, normalized)
                .apply();
        return true;
    }

    static Context wrap(Context context) {
        Locale locale = Locale.forLanguageTag(get(context));
        Configuration configuration = new Configuration(
                context.getResources().getConfiguration()
        );
        configuration.setLocale(locale);
        configuration.setLocales(new LocaleList(locale));
        return context.createConfigurationContext(configuration);
    }

    static String text(Context context, String finnish, String english) {
        String language = get(context);
        if (FINNISH.equals(language)) return finnish;
        if (ENGLISH.equals(language)) return english;
        int id = TranslationCatalog.resourceFor(english);
        return id == 0 ? english : wrap(context).getString(id);
    }

    static String stationName(Context context, String name) {
        if ("Oma asema".equals(name) || "My station".equals(name)) {
            return text(context, "Oma asema", "My station");
        }
        return name;
    }

    private static String normalize(String language) {
        if (language == null) return ENGLISH;
        String code = supportedCode(Locale.forLanguageTag(language.replace('_', '-')));
        return code != null ? code : ENGLISH;
    }

    private static String supportedCode(Locale locale) {
        // Android may use the older ISO language identifiers, even on recent releases.
        switch (locale.getLanguage()) {
            case "in": return "id";
            case "iw": return "he";
            case "tl": return "fil";
            case "no": return "nb";
            case "sr": return "sr-Latn";
            default:
                String code = locale.getLanguage();
                return index(code) >= 0 ? code : null;
        }
    }
}
