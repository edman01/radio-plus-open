package fi.radioplus.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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
        final String repository, repositoryId;

        Logo(String url, List<String> names, String repository, String repositoryId) {
            this.url = url;
            this.names = names;
            this.repository = repository;
            this.repositoryId = repositoryId;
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
        String title = clean(optText(root, "name"));
        if (title.isEmpty()) title = URI.create(url).getHost();
        JSONArray entries = root.getJSONArray("logos");
        String repositoryId = urlId(url);
        ArrayList<Logo> logos = new ArrayList<>();
        for (int i = 0; i < entries.length() && logos.size() < MAX_LOGOS; i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            ArrayList<String> names = new ArrayList<>();
            addName(names, optText(entry, "name"));
            JSONArray aliases = entry.optJSONArray("aliases");
            for (int j = 0; aliases != null && j < aliases.length() && names.size() < MAX_NAMES; j++) {
                addName(names, optText(aliases, j));
            }
            String image = resolve(url, optText(entry, "url"));
            // Android cannot decode SVG, so never offer one as a match.
            if (names.isEmpty() || image == null || isSvg(image)) continue;
            logos.add(new Logo(image, Collections.unmodifiableList(names), title, repositoryId));
        }
        if (logos.isEmpty()) throw new JSONException("Index has no usable logos");
        return new LogoIndex(title, Collections.unmodifiableList(logos));
    }

    /** Stable cache and preference key without keeping image URLs or their query strings. */
    static String urlId(String url) {
        try {
            StringBuilder name = new StringBuilder();
            for (byte value : MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8))) {
                name.append(Character.forDigit((value >> 4) & 0xf, 16)).append(Character.forDigit(value & 0xf, 16));
            }
            return name.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Returns null unless the typed address is a plain HTTPS one. */
    static String repositoryUrl(String typed) {
        String text = typed == null ? "" : typed.trim();
        if (text.isEmpty()) return null;
        URI uri = parseHttps(null, text.contains("://") ? text : "https://" + text);
        if (uri == null) return null;
        String path = uri.getPath();
        if (uri.getRawQuery() == null && (path == null || path.isEmpty() || path.endsWith("/"))) {
            uri = uri.resolve((path == null || path.isEmpty() ? "/" : "") + "index.json");
        }
        return stripFragment(uri);
    }

    /** Image addresses can be absolute or relative to the index. */
    static String resolve(String base, String address) {
        if (address == null || address.trim().isEmpty()) return null;
        return stripFragment(parseHttps(URI.create(base), address.trim()));
    }

    private static URI parseHttps(URI base, String text) {
        try {
            String encoded = text.replace(" ", "%20");
            URI uri = base == null ? URI.create(encoded) : base.resolve(encoded);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null && uri.getRawUserInfo() == null ? uri : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static String stripFragment(URI uri) {
        if (uri == null) return null;
        String clean = uri.toASCIIString();
        int fragment = clean.indexOf('#');
        return fragment < 0 ? clean : clean.substring(0, fragment);
    }

    private static boolean isSvg(String url) {
        String path = URI.create(url).getPath();
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".svg");
    }

    private static String optText(JSONObject object, String key) {
        return object.isNull(key) ? "" : object.optString(key, "");
    }

    private static String optText(JSONArray array, int index) {
        return array.isNull(index) ? "" : array.optString(index, "");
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
