package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Local change: the phone upload page's rules for names and captions, apart from Android so they can be tested. */
final class UploadRules {
    /** The launcher reads at most 100 pictures of at most 10 MB (WallpaperRotation.images). */
    static final int MAX_PICTURES = 100;
    static final long MAX_BYTES = 10 * 1024 * 1024;
    /** Uploads sort first in the TV's picker, and only these can be removed from the phone. */
    private static final String OWN_PREFIX = "a-";
    private static final Pattern PICTURE =
            Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9_.-]*\\.(jpg|jpeg|png|webp)", Pattern.CASE_INSENSITIVE);

    private UploadRules() {}

    static String fileName(String name, String unique) {
        String slug = name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        slug = slug.replaceAll("^-+|-+$", "");
        if (slug.length() > 30) slug = slug.substring(0, 30).replaceAll("-+$", "");
        if (slug.isEmpty()) slug = "photo";
        return OWN_PREFIX + slug + "-" + unique + ".jpg";
    }

    /** One line of captions.txt holds it, so tabs and line breaks cannot survive. */
    static String caption(String name) {
        if (name == null) return "";
        String clean = name.replaceAll("\\p{Cntrl}+", " ").replaceAll("\\s+", " ").trim();
        return clean.length() > WallpaperCaptions.MAX_LENGTH
                ? clean.substring(0, WallpaperCaptions.MAX_LENGTH).trim() : clean;
    }

    static boolean validPicture(String file) {
        return file != null && !file.contains("..") && PICTURE.matcher(file).matches();
    }

    static boolean ownUpload(String file) {
        return validPicture(file) && file.startsWith(OWN_PREFIX);
    }

    static boolean looksLikeJpeg(byte[] head, int length) {
        return length >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
    }

    /** captions.txt without the line for {@code file}. */
    static List<String> withoutCaption(List<String> lines, String file) {
        List<String> kept = new ArrayList<>();
        for (String line : lines) {
            if (!line.startsWith(file + "\t")) kept.add(line);
        }
        return kept;
    }
}
