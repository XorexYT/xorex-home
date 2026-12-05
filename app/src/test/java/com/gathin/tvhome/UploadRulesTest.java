package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class UploadRulesTest {
    @Test
    public void fileNamesAreSafeAndSortFirst() {
        assertEquals("a-lake-side-ab12.jpg", UploadRules.fileName("  Lake / Side! ", "ab12"));
        assertEquals("a-photo-ab12.jpg", UploadRules.fileName("../..", "ab12"));
        assertEquals("a-photo-ab12.jpg", UploadRules.fileName(null, "ab12"));
        assertTrue(UploadRules.validPicture(UploadRules.fileName("x".repeat(200), "ab12")));
    }

    @Test
    public void captionsStayOnOneLine() {
        assertEquals("Family trip", UploadRules.caption(" Family\t\n trip "));
        assertEquals(WallpaperCaptions.MAX_LENGTH, UploadRules.caption("y".repeat(500)).length());
        assertEquals("", UploadRules.caption(null));
    }

    @Test
    public void onlyPlainPictureNamesPass() {
        assertTrue(UploadRules.validPicture("n-001.jpg"));
        assertFalse(UploadRules.validPicture("../config.json"));
        assertFalse(UploadRules.validPicture("a/b.jpg"));
        assertFalse(UploadRules.validPicture("a..jpg"));
        assertFalse(UploadRules.validPicture(".hidden.jpg"));
        assertFalse(UploadRules.validPicture("captions.txt"));
    }

    @Test
    public void onlyUploadsCanBeRemoved() {
        assertTrue(UploadRules.ownUpload("a-photo-ab12.jpg"));
        assertFalse(UploadRules.ownUpload("n-001.jpg"));
        assertFalse(UploadRules.ownUpload("family.jpg"));
        assertFalse(UploadRules.ownUpload("a-../../x.jpg"));
    }

    @Test
    public void jpegIsCheckedByItsFirstBytes() {
        assertTrue(UploadRules.looksLikeJpeg(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, 3));
        assertFalse(UploadRules.looksLikeJpeg(new byte[] {'<', 'h', 't'}, 3));
        assertFalse(UploadRules.looksLikeJpeg(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, 2));
    }

    @Test
    public void removingACaptionLeavesTheOthers() {
        assertEquals(Arrays.asList("# note", "b.jpg\tB"),
                UploadRules.withoutCaption(Arrays.asList("# note", "a.jpg\tA", "b.jpg\tB"), "a.jpg"));
    }
}
