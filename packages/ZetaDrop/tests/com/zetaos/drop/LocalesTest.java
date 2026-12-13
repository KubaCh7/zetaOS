package com.zetaos.drop;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.junit.Test;

public class LocalesTest {
    private static List<Locale> l(String... tags) {
        Locale[] out = new Locale[tags.length];
        for (int i = 0; i < tags.length; i++) out[i] = Locale.forLanguageTag(tags[i]);
        return Arrays.asList(out);
    }

    @Test
    public void wantedLanguageGoesFirstAndTheOthersStay() {
        assertEquals(l("pl-PL", "en-US", "de-DE"), Locales.order(Locale.forLanguageTag("pl-PL"), l("en-US", "de-DE")));
    }

    @Test
    public void sameLanguageIsNotListedTwice() {
        assertEquals(l("en-US", "pl-PL"), Locales.order(Locale.forLanguageTag("en-US"), l("pl-PL", "en-GB")));
        assertEquals(l("pl-PL"), Locales.order(Locale.forLanguageTag("pl-PL"), l("pl-PL")));
        assertEquals(l("pl-PL"), Locales.order(Locale.forLanguageTag("pl-PL"), Collections.<Locale>emptyList()));
    }
}
