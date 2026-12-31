package fi.radioplus.app;

import org.junit.Test;

import static org.junit.Assert.*;

public final class LogoIndexUrlTest {
    @Test public void typedAddressesBecomeHttps() {
        assertEquals("https://example.org/logos.json", LogoIndex.repositoryUrl("  example.org/logos.json "));
        assertEquals("https://example.org/logos.json", LogoIndex.repositoryUrl("https://example.org/logos.json#top"));
        assertEquals("https://example.org/get?id=1", LogoIndex.repositoryUrl("https://example.org/get?id=1"));
    }

    @Test public void foldersUseIndexJson() {
        assertEquals("https://example.org/index.json", LogoIndex.repositoryUrl("example.org"));
        assertEquals("https://example.org/fr/index.json", LogoIndex.repositoryUrl("https://example.org/fr/"));
        assertEquals("https://example.org/fr/index.json", LogoIndex.repositoryUrl("https://example.org/fr/#top"));
    }

    @Test public void otherSchemesAndCredentialsAreRejected() {
        for (String address : new String[]{null, "", " ", "http://example.org/a.json", "file:///sdcard/a.json",
                "content://media/1", "https://", "https://user:pass@example.org/a.json", "https://exa mple.org"}) {
            assertNull(address, LogoIndex.repositoryUrl(address));
        }
    }

    @Test public void imagesResolveAgainstTheIndex() {
        String base = "https://example.org/fr/index.json";
        assertEquals("https://example.org/fr/img/nova.png", LogoIndex.resolve(base, "img/nova.png"));
        assertEquals("https://example.org/nova.png", LogoIndex.resolve(base, "/nova.png"));
        assertEquals("https://cdn.example.org/nova.png", LogoIndex.resolve(base, "https://cdn.example.org/nova.png"));
        assertEquals("https://example.org/fr/France%20Inter.png", LogoIndex.resolve(base, "France Inter.png"));
        assertEquals("https://example.org/fr/ch%C3%A9rie.png", LogoIndex.resolve(base, "chérie.png"));
        assertNull(LogoIndex.resolve(base, "http://example.org/nova.png"));
        assertNull(LogoIndex.resolve(base, "file:///data/nova.png"));
        assertNull(LogoIndex.resolve(base, ""));
    }
}
