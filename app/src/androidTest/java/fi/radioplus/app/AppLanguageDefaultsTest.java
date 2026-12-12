package fi.radioplus.app;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.LocaleList;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AppLanguageDefaultsTest {
    @Test public void resolvesSupportedSystemLocalesAndAliases() {
        assertEquals("en", AppLanguage.resolve(LocaleList.getEmptyLocaleList()));
        assertEquals("en", AppLanguage.resolve(LocaleList.forLanguageTags("zh-CN")));
        assertEquals("fi", AppLanguage.resolve(LocaleList.forLanguageTags("zh-CN,fi-FI,en")));
        assertEquals("sr-Latn", AppLanguage.resolve(LocaleList.forLanguageTags("sr-Latn-RS")));
        assertEquals("sr-Latn", AppLanguage.resolve(LocaleList.forLanguageTags("sr-RS")));
        assertEquals("nb", AppLanguage.resolve(LocaleList.forLanguageTags("no-NO")));
        assertEquals("fil", AppLanguage.resolve(LocaleList.forLanguageTags("tl-PH")));
        assertEquals("id", AppLanguage.resolve(LocaleList.forLanguageTags("in-ID")));
        assertEquals("he", AppLanguage.resolve(LocaleList.forLanguageTags("iw-IL")));
    }

    @Test
    public void followsSystemUntilUserPicksALanguage() {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration config = new Configuration(target.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag("fi"));
        final String testPreferences = "qa_language_" + System.nanoTime();
        // A plain configuration context would read the emulator's real preferences
        // instead of those isolated for this test on a second lookup.
        class TestContext extends ContextWrapper {
            private final Context app;
            TestContext(Context base, Context app) {
                super(base);
                this.app = app != null ? app : this;
            }
            @Override public Context getApplicationContext() { return app; }
            @Override public Context createConfigurationContext(Configuration override) {
                return new TestContext(super.createConfigurationContext(override), app);
            }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(testPreferences, mode);
            }
        }
        Context isolated = new TestContext(target.createConfigurationContext(config), null);
        try {
            assertEquals(AppLanguage.AUTO, AppLanguage.selection(isolated));
            assertEquals("fi", AppLanguage.get(isolated));
            assertEquals("fi", AppLanguage.wrap(isolated).getResources()
                    .getConfiguration().getLocales().get(0).getLanguage());
            assertTrue(AppLanguage.set(isolated, "fi"));
            assertEquals("fi", AppLanguage.get(isolated));
            assertFalse(AppLanguage.set(isolated, "fi"));
            assertTrue(AppLanguage.set(isolated, "en"));
            assertEquals("en", AppLanguage.get(isolated));
            Context english = AppLanguage.wrap(isolated);
            assertEquals("en", AppLanguage.get(english));
            assertEquals("en", english.getResources().getConfiguration().getLocales().get(0).getLanguage());
            assertTrue(AppLanguage.set(isolated, AppLanguage.AUTO));
            assertEquals("fi", AppLanguage.get(isolated));
            assertEquals("fi", AppLanguage.get(english));
            assertEquals(0, AppLanguage.selectedIndex(isolated));
            assertFalse(AppLanguage.set(isolated, AppLanguage.AUTO));
        } finally {
            target.deleteSharedPreferences(testPreferences);
        }
    }
}
