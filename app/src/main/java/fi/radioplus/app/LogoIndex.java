package fi.radioplus.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The JSON index of a logo repository. See docs/LOGOS.md for the format. */
final class LogoIndex {
    private static final int MAX_LOGOS = 20_000;
    private static final int MAX_NAMES = 16;
    private static final int MAX_NAME_LENGTH = 128;

    static final class Logo {
        final String url;
        /** The display name comes first, followed by any aliases. */
        final List<String> names;
        final String repository;

        Logo(String url, List<String> names, String repository) {
            this.url = url;
            this.names = names;
            this.repository = repository;
        }

        String name() { return names.get(0); }
    }

    final String name;
    final List<Logo> logos;

    private LogoIndex(String name, List<Logo> logos) {
        this.name = name;
        this.logos = logos;
    }

    static LogoIndex parse(String url, String json) throws JSONException {
        JSONObject root;
        try {
            root = new JSONObject(json.startsWith("\uFEFF") ? json.substring(1) : json);
        } catch (StackOverflowError nested) {
            throw new JSONException("Index is nested too deeply");
        }
        String title = clean(root.optString("name"));
        if (title.isEmpty()) title = URI.create(url).getHost();
        JSONArray entries = root.getJSONArray("logos");
        ArrayList<Logo> logos = new ArrayList<>();
        for (int i = 0; i < entries.length() && logos.size() < MAX_LOGOS; i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            ArrayList<String> names = new ArrayList<>();
            addName(names, entry.optString("name"));
            JSONArray aliases = entry.optJSONArray("aliases");
            for (int j = 0; aliases != null && j < aliases.length() && names.size() < MAX_NAMES; j++) {
                addName(names, aliases.optString(j));
            }
            String image = resolve(url, entry.optString("url"));
            // Android cannot decode SVG, so never offer one as a match.
            if (names.isEmpty() || image == null || isSvg(image)) continue;
            logos.add(new Logo(image, Collections.unmodifiableList(names), title));
        }
        if (logos.isEmpty()) throw new JSONException("Index has no usable logos");
        return new LogoIndex(title, Collections.unmodifiableList(logos));
    }

    /** Returns null unless the typed address is a plain HTTPS one. */
    static String repositoryUrl(String typed) {
        String text = typed == null ? "" : typed.trim();
        if (text.isEmpty()) return null;
        if (!text.contains("://")) text = "https://" + text;
        String url = https(URI::create, text);
        if (url == null) return null;
        URI parsed = URI.create(url);
        String path = parsed.getPath();
        return parsed.getRawQuery() == null && (path == null || path.isEmpty() || path.endsWith("/"))
                ? resolve(path == null || path.isEmpty() ? url + "/" : url, "index.json") : url;
    }

    /** Image addresses can be absolute or relative to the index. */
    static String resolve(String base, String address) {
        if (address == null || address.trim().isEmpty()) return null;
        return https(URI.create(base)::resolve, address.trim());
    }

    private interface Parser { URI parse(String text); }

    private static String https(Parser parser, String text) {
        try {
            URI uri = parser.parse(text.replace(" ", "%20"));
            boolean valid = "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null && uri.getRawUserInfo() == null;
            if (!valid) return null;
            String clean = uri.toASCIIString();
            int fragment = clean.indexOf('#');
            return fragment < 0 ? clean : clean.substring(0, fragment);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static boolean isSvg(String url) {
        String path = URI.create(url).getPath();
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".svg");
    }

    private static void addName(List<String> names, String value) {
        String name = clean(value);
        if (!name.isEmpty() && !names.contains(name)) names.add(name);
    }

    private static String clean(String value) {
        String text = value.trim();
        if (text.codePointCount(0, text.length()) <= MAX_NAME_LENGTH) return text;
        return text.substring(0, text.offsetByCodePoints(0, MAX_NAME_LENGTH));
    }
}
