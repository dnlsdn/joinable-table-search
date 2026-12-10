package it.uniroma3.jts.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Each rule of docs/contracts.md section 2 on an input whose output is written by hand. */
class NormalizerTest {

    @Test
    void lowerCaseAndTrim() {
        assertEquals("roma", Normalizer.normalize("Roma"));
        assertEquals("roma", Normalizer.normalize("  ROMA  "));
        assertEquals("la spezia", Normalizer.normalize("La Spezia"));
    }

    @Test
    void whitespaceRunsBecomeOneSpace() {
        assertEquals("la spezia", Normalizer.normalize("La \t Spezia"));
        assertEquals("la spezia", Normalizer.normalize("La\nSpezia"));
        // non-breaking space (U+00A0) and narrow no-break space (U+202F)
        assertEquals("la spezia", Normalizer.normalize("La\u00A0Spezia"));
        assertEquals("10 000", Normalizer.normalize("10\u202F000"));
    }

    @Test
    void nfkcCompatibilityForms() {
        assertEquals("file", Normalizer.normalize("\uFB01le"));          // ligature fi
        assertEquals("roma", Normalizer.normalize("\uFF32\uFF4F\uFF4D\uFF41")); // full-width
        // vulgar fraction: NFKC writes it with the fraction slash U+2044, not with "/"
        assertEquals("1\u20442", Normalizer.normalize("\u00BD"));
        // composed and decomposed "\u00E9" become the same value
        assertEquals(Normalizer.normalize("caf\u00E9"), Normalizer.normalize("cafe\u0301"));
    }

    @Test
    void invisibleFormatCharactersRemoved() {
        assertEquals("roma", Normalizer.normalize("Ro\u200Bma"));  // zero-width space
        assertEquals("roma", Normalizer.normalize("\u200ERoma"));  // left-to-right mark
        assertEquals("roma", Normalizer.normalize("Ro\u00ADma"));  // soft hyphen
    }

    @Test
    void imageSizeMarkersRemoved() {
        // issue #6: the flag icon of Wikipedia left as "<W>x<H>px" before the name
        assertEquals("spain", Normalizer.normalize("23x15px Spain"));
        assertEquals(Normalizer.normalize("Spain"), Normalizer.normalize("23x15px Spain"));
        assertEquals("united kingdom united states",
                Normalizer.normalize("23x15px United Kingdom 23x15px United States"));
        assertEquals("preceded by cara black & liezel huber",
                Normalizer.normalize("Preceded by 23x15px Cara Black & 23x16px Liezel Huber"));
        assertEquals("southampton", Normalizer.normalize("Southampton23x15px"));   // glued
        assertEquals("sh 75 →", Normalizer.normalize("SH 75 x20px →"));  // height only
        assertEquals("tetrahedral", Normalizer.normalize("Tetrahedral 40px"));       // width only
        assertEquals("313,399,000", Normalizer.normalize("10px 313,399,000"));
        assertEquals("spain", Normalizer.normalize("23X15PX Spain"));               // upper case
        assertNull(Normalizer.normalize("23x15px"));    // only the icon: no value
        assertNull(Normalizer.normalize(" 23x15px —"));  // icon then a placeholder
        // not image sizes: kept unchanged
        assertEquals("1x2", Normalizer.normalize("1x2"));
        assertEquals("px", Normalizer.normalize("PX"));
        assertEquals("12pxl", Normalizer.normalize("12pxl"));
        assertEquals("a12px", Normalizer.normalize("a12px"));
        // found by the Java-Python comparison on the sample: the "x" of "px" is not a separator
        assertEquals("18px12px", Normalizer.normalize("18px12px"));
        assertEquals("( royal)", Normalizer.normalize("(25px Royal)"));   // punctuation is a border
    }

    @Test
    void nullValues() {
        assertNull(Normalizer.normalize(null));
        assertNull(Normalizer.normalize(""));
        assertNull(Normalizer.normalize("   "));
        assertNull(Normalizer.normalize("\u00A0"));
        assertNull(Normalizer.normalize("-"));
        assertNull(Normalizer.normalize(" \u2014 "));  // em dash with spaces
        assertNull(Normalizer.normalize("N/A"));
        assertNull(Normalizer.normalize("?"));
        assertNull(Normalizer.normalize("\u2013"));           // en dash
        assertNull(Normalizer.normalize("Unknown"));
        assertNull(Normalizer.normalize("TBA"));
    }

    @Test
    void shortValuesWithAMeaningAreKept() {
        assertEquals("0", Normalizer.normalize("0"));
        assertEquals("no", Normalizer.normalize("No"));
        assertEquals("1990", Normalizer.normalize("1990"));
        assertEquals("-5", Normalizer.normalize("-5"));
        assertEquals("x", Normalizer.normalize("X"));          // a check mark, not a null
        assertEquals("vacant", Normalizer.normalize("Vacant"));
    }

    @Test
    void cleanKeepsPlaceholders() {
        assertEquals("n/a", Normalizer.clean(" N/A "));
        assertEquals("", Normalizer.clean("  "));
    }
}
