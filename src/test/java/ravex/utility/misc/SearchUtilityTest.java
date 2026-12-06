package ravex.utility.misc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchUtilityTest {

    @Test
    void lower_handlesNullAndCase() {
        assertEquals("", SearchUtility.lower(null));
        assertEquals("abc", SearchUtility.lower("ABC"));
    }

    @Test
    void stripDiacritics_removesAccents() {
        assertEquals("cafe", SearchUtility.stripDiacritics("café"));
        assertEquals("", SearchUtility.stripDiacritics(null));
    }

    @Test
    void mapKeys_swapsLayouts() {
        // russian key -> english key
        assertEquals("q", SearchUtility.mapKeys("й", true));
        // english key -> russian key
        assertEquals("й", SearchUtility.mapKeys("q", false));
    }

    @Test
    void translit_transliteratesCyrillic() {
        assertEquals("privet", SearchUtility.translit("привет"));
    }

    @Test
    void swapShaScha_swapsOnlyShaAndShcha() {
        assertEquals("щш", SearchUtility.swapShaScha("шщ"));
        assertEquals("abc", SearchUtility.swapShaScha("abc"));
    }

    @Test
    void findMatch_returnsIndexAndLength() {
        assertArrayEquals(new int[]{2, 1}, SearchUtility.findMatch("Hello", "l"));
        assertNull(SearchUtility.findMatch("Hello", "zzz"));
        assertArrayEquals(new int[]{0, 0}, SearchUtility.findMatch("Hello", ""));
    }

    @Test
    void matches_detectsSubsequence() {
        assertTrue(SearchUtility.matches("Hello", "ell"));
        assertFalse(SearchUtility.matches("Hello", "xyz"));
    }
}